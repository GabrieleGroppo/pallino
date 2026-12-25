package me.pallino.data.sync

import androidx.test.core.app.ApplicationProvider
import me.pallino.data.SpaceId
import me.pallino.data.account.CloudResult
import me.pallino.data.account.MemoryVault
import me.pallino.data.account.remote.CloudAccountRepository
import me.pallino.data.account.remote.HttpCloudApi
import me.pallino.data.account.remote.VaultCloudSession
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.local.RoomStore
import me.pallino.data.remote.CloudHttp
import me.pallino.data.remote.EventStream
import me.pallino.data.remote.HttpTransport
import me.pallino.data.spaces.SyncSpacesResult
import me.pallino.data.spaces.local.RoomSpaceSyncStore
import me.pallino.data.spaces.remote.HttpSpacesApi
import me.pallino.data.spaces.remote.SseSpaceEvents
import me.pallino.data.sync.local.RoomContentSyncStore
import me.pallino.data.sync.remote.CloudContentSyncRepository
import me.pallino.data.sync.remote.HttpSyncApi
import me.pallino.data.sharing.SharingRefusal
import me.pallino.data.sharing.SharingResult
import me.pallino.data.sharing.SpaceRole
import me.pallino.data.sharing.local.RoomSharingStore
import me.pallino.data.sharing.remote.CloudSharingRepository
import me.pallino.data.sharing.remote.HttpSharingApi
import me.pallino.data.spaces.local.RoomSpaceRepository
import me.pallino.data.sync.remote.CloudCapabilitiesRepository
import me.pallino.data.sync.remote.HttpCapabilitiesApi
import me.pallino.data.projects.PendingProject
import me.pallino.data.sync.PendingNote
import me.pallino.data.spaces.LocalSpaces
import me.pallino.data.spaces.SpaceSyncStore
import me.pallino.data.remote.HttpRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.util.UUID

/**
 * The sync engine against a real pallino-cloud: TEST_CLOUD_URL is its address (http://127.0.0.1:8080), with open
 * registration. Skipped without it, as the backend's tests are without TEST_DATABASE_URL. Each test makes its own
 * account, and two phones on it, each with its own database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CloudServerSyncTest {
    private val server: String? = System.getenv("TEST_CLOUD_URL")
    private val email = "sync-${UUID.randomUUID()}@example.test"
    private val password = "a passphrase long enough"
    private val opened = mutableListOf<PallinoDatabase>()
    private val folders = mutableListOf<java.io.File>()

    /** Another client of the account, or another account, as the web would be: the API by hand. */
    private fun call(method: String, path: String, token: String? = null, body: String? = null): JsonObject {
        val headers = buildMap { put("Content-Type", "application/json"); token?.let { put("Authorization", "Bearer $it") } }
        val answer = JdkTransport().send(HttpRequest(method, server + path, headers, body))
        assertTrue("$method $path: ${answer.status} ${answer.body}", answer.status in 200..299)
        return if (answer.body.isBlank()) JsonObject(emptyMap()) else Json.parseToJsonElement(answer.body).let { it as? JsonObject ?: JsonObject(mapOf("list" to it)) }
    }

    /**
     * Signs in (or registers) through [attempt], waiting when the server says there were too many attempts: it allows
     * 20 a minute from one address, and these tests make about as many.
     */
    private suspend fun signedIn(attempt: suspend () -> CloudResult<*>) {
        repeat(4) {
            when (val r = attempt()) {
                is CloudResult.Ok -> return
                is CloudResult.Failed -> if (r.error == me.pallino.data.account.CloudError.TooManyAttempts) kotlinx.coroutines.delay(20_000)
                    else throw AssertionError("signing in: ${r.error}")
            }
        }
        throw AssertionError("signing in: too many attempts")
    }

    /** One phone: its database, its session on the account, its engine, and the bodies of its POST /v1/sync. */
    private inner class Phone {
        val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { opened += it }
        val data = RoomStore(db, Clock.systemUTC(), Dispatchers.Unconfined).also { it.prepare() }
        val syncs = mutableListOf<String>()
        private val real = JdkTransport()
        private val http = CloudHttp(HttpTransport { r -> if (r.url.endsWith("/v1/sync")) syncs += r.body!!; real.send(r) }, Dispatchers.Unconfined)
        private val api = HttpCloudApi(http)
        private val session = VaultCloudSession(api, MemoryVault(), Clock.systemUTC())
        val account = CloudAccountRepository(api, session)
        private val spaces = RoomSpaceSyncStore(data)
        val store = RoomContentSyncStore(data, spaces)
        /** How often the engine read or wrote here: through the stores' interfaces, counted. */
        var touched = 0
        private val countedSpaces = object : SpaceSyncStore by spaces {
            override suspend fun read() = spaces.read().also { touched++ }
            override suspend fun forAccount(account: String) = spaces.forAccount(account).also { touched++ }
        }
        private val countedStore = object : ContentSyncStore by store {
            override suspend fun apply(account: String, sentSpaces: LocalSpaces, sent: List<PendingProject>, delta: SyncDelta, initial: Boolean,
                sentNotes: List<PendingNote>, sentTasks: List<PendingTask>) = store.apply(account, sentSpaces, sent, delta, initial, sentNotes, sentTasks).also { touched++ }
            override suspend fun prepareNotes(quietSince: java.time.Instant) = store.prepareNotes(quietSince).also { touched++ }
            override suspend fun prepareTasks() = store.prepareTasks().also { touched++ }
        }
        private val capabilities = CloudCapabilitiesRepository(session, HttpCapabilitiesApi(http))
        val sync = CloudContentSyncRepository(session, HttpSyncApi(http), HttpSpacesApi(http), countedSpaces, countedStore,
            SseSpaceEvents(session, EventStream { error("not used") }, Dispatchers.Unconfined), capabilities,
            // a minute ahead: a text just written doesn't wait for its quiet before it goes
            Clock.offset(Clock.systemUTC(), java.time.Duration.ofMinutes(1)))
        val sharing = CloudSharingRepository(session, HttpSharingApi(http), RoomSharingStore(data), capabilities, sync)
        val versions = me.pallino.data.notes.remote.CloudNoteVersionRepository(session,
            me.pallino.data.notes.remote.HttpVersionsApi(http), capabilities, sync)
        val spacesHere = RoomSpaceRepository(data)
        suspend fun spaceId(name: String) = data.edit { spaces.first { it.name == name }.id }

        /** The access token of this phone's session, for the API by hand: no new sign-in (the server limits them). */
        suspend fun token() = (session.authorized { _, token -> CloudResult.Ok(token) } as CloudResult.Ok).value
        /** A new account, signed in; made already when only the sign-in after it waited. */
        suspend fun register(email: String, name: String) = signedIn {
            account.register(server!!, email, name, "Test", password).let { r ->
                if (r is CloudResult.Failed && r.error == me.pallino.data.account.CloudError.EmailTaken) account.signIn(server, email, password) else r
            }
        }
        suspend fun projects() = data.edit { projects.map { it.name }.toSet() }
        suspend fun notes() = data.edit { notes.associate { it.title to it.body } }
        suspend fun note(title: String) = data.edit { notes.first { it.title == title } }
        suspend fun write(title: String, body: String, space: String? = null) = data.edit {
            addNote(me.pallino.data.Note(me.pallino.data.NoteId.new(), space?.let { n -> spaces.first { it.name == n }.id } ?: spaces.first().id, title, body))
        }
        suspend fun spaceNames() = data.edit { spaces.map { it.name } }
        /** Its pictures, in a folder of its own, and those on the account. */
        val attachments by lazy {
            val folder = java.nio.file.Files.createTempDirectory("pictures").toFile().also { folders += it }
            val context = object : android.content.ContextWrapper(ApplicationProvider.getApplicationContext<android.content.Context>()) {
                override fun getFilesDir() = folder
            }
            me.pallino.data.attachments.local.LocalAttachmentRepository(context, data, Clock.systemUTC(), Dispatchers.Unconfined)
        }
        val blobs by lazy {
            me.pallino.data.blobs.remote.CloudBlobRepository(session,
                me.pallino.data.blobs.remote.HttpBlobApi(me.pallino.data.remote.UrlConnectionByteTransport(), Dispatchers.Unconfined),
                me.pallino.data.blobs.local.RoomBlobStore(data), attachments, capabilities, null, Dispatchers.Unconfined)
        }
        /** The first space here, called [name], and its id on the account once it has one. */
        suspend fun rename(name: String) = data.edit { val s = spaces.first(); updateSpace(s.id, s.copy(name = name)) }
        suspend fun remoteSpace() = data.editWithSync { editor, dao -> dao.spaceSync().first { it.spaceId == editor.spaces.first().id.value }.remoteId!! }
        /** Syncs until nothing is due, as the scheduler would; how many syncs that took. */
        suspend fun settle(): Int {
            repeat(5) { n -> if (sync.check() == SyncCheck.UpToDate) return n; assertEquals(SyncSpacesResult.Synced, sync.sync()) }
            return -1
        }
        suspend fun add(vararg names: String) = data.edit { val space = spaces.first().id; names.forEach { addProject(space, it) } }
    }

    private lateinit var a: Phone

    /** A second phone on the same account, signed in when a test first needs it. */
    private val b by lazy { Phone().also { runBlocking { signedIn { it.account.signIn(server!!, email, password) } } } }

    @Before fun signIn() = runBlocking {
        assumeTrue("TEST_CLOUD_URL not set", server != null)
        a = Phone()
        a.register(email, "Ada")
    }

    @After fun close() {
        opened.forEach { it.close() }
        folders.forEach { it.deleteRecursively() }
    }

    @Test fun aChangeOnOnePhoneReachesTheOtherAndThenTheCheckIsOneRequest() = runBlocking {
        a.add("Thesis")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertTrue("Thesis" in b.projects())

        a.syncs.clear()
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(1, a.syncs.size)
        assertEquals("""{"since":${a.store.cursor()},"epoch":"${a.store.epoch()}"}""", a.syncs.single())

        b.add("From the other phone")
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncCheck.Due, a.sync.check())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue("From the other phone" in a.projects())
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(SyncCheck.UpToDate, b.sync.check().let { if (it == SyncCheck.Due) { b.sync.sync(); b.sync.check() } else it })
    }

    @Test fun projectIconsReachTheOtherPhoneAndCanBeChangedAndRemovedOnTheirOwn() = runBlocking {
        val capabilities = call("GET", "/v1/capabilities")["sync"] as? JsonObject
        assumeTrue("server without project icons", capabilities?.get("project_icons")?.jsonPrimitive?.content == "true")
        a.add("Thesis")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals("school", b.data.edit { projects.single().icon })
        b.data.edit { setProjectIcon(projects.single().id, "book") }
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals("book", a.data.edit { projects.single().icon })
        a.data.edit { setProjectIcon(projects.single().id, "") }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals("", b.data.edit { projects.single().icon })
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    @Test fun aFirstConnectionLongerThanOnePageArrivesWhole() = runBlocking {
        // more than a page of 500: the round has to go on with the page the server gave, not start again
        b.add(*Array(520) { "Project $it" })
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(520, a.projects().count { it.startsWith("Project ") })
        assertEquals(SyncCheck.UpToDate, a.sync.check())
    }

    @Test fun notesFromAnotherClientLeaveTheProjectsAsTheyAre() = runBlocking {
        a.add("Thesis")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        val token = a.token()
        val space = a.remoteSpace()
        val now = java.time.Instant.now().toString()
        // more than a page of them, and one deleted: the app doesn't keep notes in step yet
        val ids = List(520) { UUID.randomUUID().toString() }
        ids.chunked(200).forEach { chunk ->
            val notes = chunk.joinToString(",") { id ->
                """{"id":"$id","space_id":"$space","project_id":null,"updated_at":"$now","base_revision":0,"data":{"schema":1,"type":"note"},""" +
                    """"text":{"title":"Note","body":"From the web","updated_at":"$now","base_revision":0,"blobs":[]}}"""
            }
            call("POST", "/v1/sync", token, """{"since":0,"notes":[$notes]}""")
        }
        call("POST", "/v1/sync", token, """{"since":0,"deleted":[{"kind":"note","id":"${ids.first()}","deleted_at":"$now","base_revision":0}]}""")
        assertEquals(SyncCheck.Due, a.sync.check())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(setOf("Thesis"), a.projects())
        assertEquals(SyncCheck.UpToDate, a.sync.check())
    }

    @Test fun aSpaceSharedByAnotherAccountComesAndGoesWithItsProjects() = runBlocking {
        val anna = "anna-${UUID.randomUUID()}@example.test"
        val c = Phone()
        c.register(anna, "Anna")
        a.rename("Casa")
        a.add("Shopping")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(c.settle() >= 0)
        val space = a.remoteSpace()
        val link = call("POST", "/v1/spaces/$space/invitations", a.token()).getValue("link").jsonPrimitive.content
        call("POST", "/v1/invitations/accept", c.token(), """{"token":"${link.substringAfter('#')}","name":"Anna"}""")

        assertTrue(c.settle() >= 1)
        assertTrue("Casa" in c.spaceNames())
        assertTrue("Shopping" in c.projects())

        // a member can't rename the owner's space: the account ignores it, and her phone takes its name back
        c.data.edit { val s = spaces.first { it.name == "Casa" }; updateSpace(s.id, s.copy(name = "Mine")) }
        assertTrue(c.settle() >= 1)
        assertTrue("Casa" in c.spaceNames())
        assertTrue(a.settle() >= 0)
        assertEquals(listOf("Casa"), a.spaceNames())

        // the owner removes her: she loses the space and what is in it, on her phone too (not to her trash), and her
        // phone sends nothing back
        val members = call("GET", "/v1/spaces/$space/members", a.token()).getValue("list").jsonArray
        val her = members.map { it.jsonObject }.first { it.getValue("role").jsonPrimitive.content == "member" }.getValue("id").jsonPrimitive.content
        call("DELETE", "/v1/spaces/$space/members/$her", a.token())
        assertTrue(c.settle() >= 1)
        assertTrue("Casa" !in c.spaceNames())
        assertTrue("Shopping" !in c.projects())
        assertTrue(c.data.edit { trash.isEmpty() })
        assertEquals(listOf("Casa"), a.spaceNames())
        assertTrue("Shopping" in a.projects())
        assertTrue(a.settle() >= 0)
        assertEquals(listOf("Casa"), a.spaceNames())
    }

    @Test fun aSharedSpaceWithTheNameOfOneHereSettles() = runBlocking {
        // both accounts have a "Personal". Hers sorts first by id, so by ids alone the owner's would take the number,
        // which her phone can't give it on the account: hers has to take it
        val anna = "anna-${UUID.randomUUID()}@example.test"
        val c = Phone()
        c.register(anna, "Anna")
        c.data.edit {
            val first = spaces.first().id
            val low = SpaceId("00000000-" + UUID.randomUUID().toString().substring(9))
            takeSpace(low, "Home", 1, "")
            deleteSpace(first, null)
            updateSpace(low, spaceOf(low)!!.copy(name = "Personal"))
        }
        a.add("Shopping")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(c.settle() >= 0)
        val space = a.remoteSpace()
        val link = call("POST", "/v1/spaces/$space/invitations", a.token()).getValue("link").jsonPrimitive.content
        call("POST", "/v1/invitations/accept", c.token(), """{"token":"${link.substringAfter('#')}","name":"Anna"}""")
        val syncs = c.settle()
        assertTrue("never settled: ${c.spaceNames()}", syncs >= 1)
        assertEquals(setOf("Personal", "Personal 2"), c.spaceNames().toSet())
        val shared = c.data.edit { spaces.first { it.id.value == space }.name }
        assertEquals("Personal", shared)
        assertTrue("Shopping" in c.projects())
        assertTrue(a.settle() >= 0)
        assertEquals(listOf("Personal"), a.spaceNames())
    }

    @Test fun aProjectTheServerRefusesWaitsAndTheRestGoes() = runBlocking {
        val long = "x".repeat(101)
        a.add(long, "Fine")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(listOf(RefusedProject(long, "name")), a.sync.observeRefused().first())
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(setOf("Fine"), b.projects())
    }

    /**
     * After the operator restores the server's database, `migrate rotate-epochs` gives every account a new history:
     * TEST_CLOUD_ROTATE_EPOCHS is a command that runs it. The phone starts again from the start and keeps its data.
     */
    @Test fun aServerRestoredFromABackupIsSyncedAgainFromTheStart() = runBlocking {
        val rotate = System.getenv("TEST_CLOUD_ROTATE_EPOCHS")
        assumeTrue("TEST_CLOUD_ROTATE_EPOCHS not set", rotate != null)
        a.add("Thesis")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        val before = a.store.epoch()
        assertEquals(0, ProcessBuilder(rotate).inheritIO().start().waitFor())
        assertEquals(SyncCheck.Due, a.sync.check())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(a.store.epoch() != before)
        assertEquals(setOf("Thesis"), a.projects())
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        // the other phone, still on the old history, starts again too and finds the same
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(setOf("Thesis"), b.projects())
    }

    @Test fun aSyncWithNothingNewIsOneRequestAndTouchesNothingHere() = runBlocking {
        a.add("Thesis")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        a.syncs.clear()
        a.touched = 0
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(listOf("""{"since":${a.store.cursor()},"epoch":"${a.store.epoch()}"}"""), a.syncs)
        assertEquals(0, a.touched)
    }

    @Test fun whatChangedElsewhereComesInTheSameOneRequest() = runBlocking {
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        b.add("From the other phone")
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        a.syncs.clear()
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(1, a.syncs.size)
        assertTrue("From the other phone" in a.projects())
        assertEquals(SyncCheck.UpToDate, a.sync.check())
    }

    @Test fun onlyTheSpacesChangedHereGo() = runBlocking {
        a.data.edit { addSpace("Uni", 3) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        a.data.edit { val s = spaces.first { it.name == "Uni" }; updateSpace(s.id, s.copy(name = "University")) }
        a.syncs.clear()
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        val sent = Json.parseToJsonElement(a.syncs.first()).jsonObject.getValue("spaces").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
        assertEquals(listOf("University"), sent)
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertTrue("University" in b.spaceNames())
    }

    @Test fun whatAMemberHadOnlyOnHerPhoneInASpaceSheLosesGoesToHerTrash() = runBlocking {
        val anna = "anna-${UUID.randomUUID()}@example.test"
        val c = Phone()
        c.register(anna, "Anna")
        a.rename("Casa")
        a.add("Shopping")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(c.settle() >= 0)
        val space = a.remoteSpace()
        val link = call("POST", "/v1/spaces/$space/invitations", a.token()).getValue("link").jsonPrimitive.content
        call("POST", "/v1/invitations/accept", c.token(), """{"token":"${link.substringAfter('#')}","name":"Anna"}""")
        assertTrue(c.settle() >= 1)
        // only on her phone: it hasn't gone yet when she is removed, and then the account refuses it (invalid_space)
        c.data.edit { addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first { it.name == "Casa" }.id, "Buy milk")) }
        val members = call("GET", "/v1/spaces/$space/members", a.token()).getValue("list").jsonArray
        val her = members.map { it.jsonObject }.first { it.getValue("role").jsonPrimitive.content == "member" }.getValue("id").jsonPrimitive.content
        call("DELETE", "/v1/spaces/$space/members/$her", a.token())
        assertTrue(c.settle() >= 1)
        assertTrue("Casa" !in c.spaceNames())
        val trashed = c.data.edit { trash.toList() }
        assertEquals(1, trashed.size)
        assertEquals(listOf("Buy milk"), trashed.single().tasks.map { it.title })
        // and nothing of it went back to the account
        assertEquals(listOf("Casa"), a.spaceNames())
        assertTrue(c.spaceNames().none { it.startsWith("Casa") })
    }

    @Test fun anInvitationMadeByTheOwnerLetsAnotherAccountInAndBothSeeWhoIsThere() = runBlocking {
        val anna = "anna-${UUID.randomUUID()}@example.test"
        val c = Phone()
        c.register(anna, "Anna")
        a.rename("Casa")
        a.add("Shopping")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(c.settle() >= 0)
        val casa = a.spaceId("Casa")
        assertTrue(a.sharing.observeAvailable().first())
        assertEquals(SpaceRole.Owner, a.sharing.observeSharing(casa).first()?.role)

        val invitation = (a.sharing.invite(casa) as SharingResult.Done).value
        assertTrue(invitation.link.contains("/invite#"))
        val preview = (c.sharing.preview(invitation.link) as SharingResult.Done).value
        assertEquals("Casa", preview.spaceName)
        assertEquals(1, preview.members)
        assertEquals(SharingResult.Done(Unit), c.sharing.accept(invitation.link, "Anna B."))
        // accepting synced: the space and its projects are there at once
        assertTrue("Shopping" in c.projects())
        val hers = c.sharing.observeSharing(c.spaceId("Casa")).first()!!
        assertEquals(SpaceRole.Member, hers.role)
        assertEquals(listOf("Ada Test" to SpaceRole.Owner, "Anna B." to SpaceRole.Member), hers.members.map { it.name to it.role })
        // the owner's phone hears of her at its next sync
        assertTrue(a.settle() >= 1)
        assertEquals(2, a.sharing.observeSharing(casa).first()!!.members.size)
        // a link works once
        assertEquals(SharingResult.Refused(SharingRefusal.Gone), c.sharing.preview(invitation.link))
        // and a member neither invites nor deletes it here: deleting would take its projects for everyone
        assertEquals(SharingResult.Refused(SharingRefusal.NotOwner), c.sharing.invite(c.spaceId("Casa")))
        assertEquals(null, c.spacesHere.delete(c.spaceId("Casa"), null))
        assertTrue("Casa" in c.spaceNames())
    }

    @Test fun aMemberWhoLeavesLosesTheSpaceAndTheOwnerCanRemoveAnother() = runBlocking {
        val anna = "anna-${UUID.randomUUID()}@example.test"
        val brunoMail = "bruno-${UUID.randomUUID()}@example.test"
        val c = Phone()
        c.register(anna, "Anna")
        val d = Phone()
        d.register(brunoMail, "Bruno")
        a.rename("Casa")
        a.add("Shopping")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        val casa = a.spaceId("Casa")
        for (phone in listOf(c, d)) {
            assertTrue(phone.settle() >= 0)
            val link = (a.sharing.invite(casa) as SharingResult.Done).value.link
            assertEquals(SharingResult.Done(Unit), phone.sharing.accept(link, ""))
        }
        assertEquals(SharingResult.Done(Unit), c.sharing.leave(c.spaceId("Casa")))
        assertTrue("Casa" !in c.spaceNames())
        assertTrue("Shopping" !in c.projects())
        assertTrue(a.settle() >= 1)
        val other = a.sharing.observeSharing(casa).first()!!.members.single { it.role == SpaceRole.Member }
        assertEquals(SharingResult.Done(Unit), a.sharing.remove(casa, other.id))
        assertEquals(1, a.sharing.observeSharing(casa).first()!!.members.size)
        assertTrue(d.settle() >= 1)
        assertTrue("Casa" !in d.spaceNames())
        // the owner keeps everything
        assertEquals(listOf("Casa"), a.spaceNames())
        assertTrue("Shopping" in a.projects())
    }

    @Test fun aNoteWrittenOnOnePhoneReachesTheOtherWithItsText() = runBlocking {
        a.write("Thesis", "# Thesis\nChapter one")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals("# Thesis\nChapter one", b.notes()["Thesis"])
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    @Test fun aPinHereAndATextThereAreBothKept() = runBlocking {
        a.write("Shopping", "milk")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val id = a.note("Shopping").id
        a.data.edit { updateNote(note(id)!!.copy(pinned = true)) }
        b.data.edit { updateNote(note(id)!!.copy(body = "milk, eggs")) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        a.syncs.clear()
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        for (phone in listOf(a, b)) {
            val n = phone.note("Shopping")
            assertTrue(n.pinned)
            assertEquals("milk, eggs", n.body)
        }
        // pinning sent the header only: the text went from the phone that wrote it
        assertTrue(a.syncs.none { it.contains("milk, eggs") && it.contains("\"text\"") })
    }

    @Test fun aTextWrittenOnTwoPhonesHasWhatBothWrote() = runBlocking {
        a.write("Trip", "Hotel\n\nTickets")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val id = a.note("Trip").id
        a.data.edit { updateNote(note(id)!!.copy(body = "Hotel in Rome\n\nTickets")) }
        Thread.sleep(20)
        b.data.edit { updateNote(note(id)!!.copy(body = "Hotel\n\nTickets bought")) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals("Hotel in Rome\n\nTickets bought", a.note("Trip").body)
        assertEquals("Hotel in Rome\n\nTickets bought", b.note("Trip").body)
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    /** As marks from before version 18 are. */
    private suspend fun Phone.forgetTheTextItCameFrom(id: me.pallino.data.NoteId) =
        data.editWithSync { _, dao -> dao.upsertNoteSync(listOf(dao.noteSync(listOf(id.value)).single().copy(textBase = null))) }

    @Test fun ofTwoTextsFromOneNotKnownTheLaterIsTheNotesAndTheOtherIsInItsVersions() = runBlocking {
        a.write("Plan", "first")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val id = a.note("Plan").id
        a.data.edit { updateNote(note(id)!!.copy(body = "from the first phone")) }
        Thread.sleep(20)
        b.data.edit { updateNote(note(id)!!.copy(body = "from the second phone")) }
        listOf(a, b).forEach { it.forgetTheTextItCameFrom(id) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals("from the second phone", a.note("Plan").body)
        assertEquals("from the second phone", b.note("Plan").body)
        val versions = call("GET", "/v1/notes/${id.value}/versions", a.token()).getValue("list").jsonArray
        assertTrue(versions.isNotEmpty())
        val kept = versions.map { v -> call("GET", "/v1/notes/${id.value}/versions/${v.jsonObject.getValue("id").jsonPrimitive.content}", a.token()) }
        assertTrue(kept.any { it.getValue("body").jsonPrimitive.content == "from the first phone" })
    }

    @Test fun aNoteDeletedOnOnePhoneGoesToTheOthersTrash() = runBlocking {
        a.write("Old", "gone soon")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        a.data.edit { deleteNote(note(notes.first { it.title == "Old" }.id)!!.id) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertTrue("Old" !in b.notes())
        assertTrue(b.data.edit { trash.any { t -> t.notes.any { it.title == "Old" } } })
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    @Test fun notesFromBeforeTheSyncGoUpAndAnIdThatIsntAUuidGetsOne() = runBlocking {
        // as an old backup would have left them
        a.data.edit {
            addNote(me.pallino.data.Note(me.pallino.data.NoteId.new(), spaces.first().id, "Kept", "from before"))
            val n = notes.first { it.title == "Kept" }
            changeNoteId(n.id, me.pallino.data.NoteId("7"))
            addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Read it", noteId = me.pallino.data.NoteId("7")))
        }
        a.data.editWithSync { _, dao -> dao.clearNoteSync() }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        val kept = a.note("Kept")
        assertTrue(kept.id.value != "7" && kept.id.value.length == 36)
        assertEquals(kept.id, a.data.edit { tasks.first { it.title == "Read it" }.noteId })
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals("from before", b.notes()["Kept"])
    }

    @Test fun aFirstConnectionWithManyNotesAndALongOneArrivesWhole() = runBlocking {
        val long = "word ".repeat(100_000)
        a.data.edit {
            val space = spaces.first().id
            repeat(600) { addNote(me.pallino.data.Note(me.pallino.data.NoteId.new(), space, "Note $it", "text $it")) }
            addNote(me.pallino.data.Note(me.pallino.data.NoteId.new(), space, "Long", long))
        }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(a.syncs.size >= 4)
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val there = b.notes()
        assertEquals(601, there.size)
        // as the first phone saved it (a text's last space doesn't stay), byte for byte
        assertEquals(a.notes()["Long"], there["Long"])
        assertEquals(long.trimEnd().length, there["Long"]!!.length)
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    @Test fun aNoteInASharedSpaceReachesTheMemberAndGoesWithTheSpace() = runBlocking {
        val anna = "anna-${UUID.randomUUID()}@example.test"
        val c = Phone()
        c.register(anna, "Anna")
        a.rename("Casa")
        a.write("Groceries", "bread", "Casa")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(c.settle() >= 0)
        val casa = a.spaceId("Casa")
        val link = (a.sharing.invite(casa) as SharingResult.Done).value.link
        assertEquals(SharingResult.Done(Unit), c.sharing.accept(link, ""))
        assertEquals("bread", c.notes()["Groceries"])
        // she writes in it too, and the owner gets it
        c.data.edit { updateNote(notes.first { it.title == "Groceries" }.copy(body = "bread, butter")) }
        assertTrue(c.settle() >= 1)
        assertTrue(a.settle() >= 1)
        assertEquals("bread, butter", a.notes()["Groceries"])
        // out of the space: the note is the account's, so it goes from her phone without her trash
        assertEquals(SharingResult.Done(Unit), c.sharing.leave(c.spaceId("Casa")))
        assertTrue("Groceries" !in c.notes())
        assertTrue(c.data.edit { trash.none { t -> t.notes.any { it.title == "Groceries" } } })
        assertEquals("bread, butter", a.notes()["Groceries"])
    }

    @Test fun anEarlierTextIsInTheHistoryAndComesBackOnBothPhones() = runBlocking {
        a.write("Essay", "draft one")
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val id = a.note("Essay").id
        // both phones write it from a text not known any more: the later is kept, and the other set aside (the same account
        // replacing its own text within ten minutes keeps no version: API.md, «Versioni»)
        a.data.edit { updateNote(note(id)!!.copy(body = "draft A")) }
        Thread.sleep(20)
        b.data.edit { updateNote(note(id)!!.copy(body = "draft B")) }
        listOf(a, b).forEach { it.forgetTheTextItCameFrom(id) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals("draft B", a.note("Essay").body)
        assertTrue(a.versions.observeAvailable().first())
        val listed = (a.versions.versions(id) as me.pallino.data.notes.VersionsResult.Done).value
        val earlier = listed.first { (a.versions.version(id, it.id) as me.pallino.data.notes.VersionsResult.Done).value.body == "draft A" }
        assertEquals(me.pallino.data.notes.VersionsResult.Done(Unit), a.versions.restore(id, earlier.id))
        assertEquals("draft A", a.note("Essay").body)
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals("draft A", b.note("Essay").body)
        // a note only on this phone has no history yet
        a.data.edit { addNote(me.pallino.data.Note(me.pallino.data.NoteId("00000000-0000-4000-8000-${UUID.randomUUID().toString().takeLast(12)}"), spaces.first().id, "Local", "x")) }
        assertEquals(me.pallino.data.notes.VersionsResult.NotOnAccount, a.versions.versions(a.note("Local").id))
    }

    /** Whether the server keeps tasks (phase 4 of pallino-cloud): without it these tests have nothing to try. */
    private fun assumeTasks() = assumeTrue("the server doesn't keep tasks", "task" in (call("GET", "/v1/capabilities")["sync"] as? JsonObject)
        ?.get("kinds")?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty())

    private suspend fun Phone.task(title: String) = data.edit { tasks.first { it.title == title } }

    @Test fun aTaskWithItsSubtaskAndItsNoteReachesTheOtherPhone() = runBlocking {
        assumeTasks()
        val (note, parent) = a.data.edit {
            val n = addNote(me.pallino.data.Note(me.pallino.data.NoteId.new(), spaces.first().id, "Trip", "to Turin"))
            n to addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Book the train",
                day = java.time.LocalDate.of(2026, 12, 1), prio = 2, who = me.pallino.data.ME, noteId = n.id))
        }
        a.data.edit { addSubtask(parent.id, me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Pick the seats")) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val there = b.task("Book the train")
        assertEquals(note.id, there.noteId)
        assertEquals(me.pallino.data.ME, there.who)
        assertEquals(java.time.LocalDate.of(2026, 12, 1), there.day)
        assertEquals(parent.id, b.task("Pick the seats").parentId)
        // "me" went as this account's membership in the space
        assertTrue(a.syncs.none { it.contains("\"who\":\"me\"") })
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    /** The account takes a link off a task that isn't in its note's space: moved together, note and task stay linked. */
    @Test fun aNoteMovedToAnotherSpaceKeepsItsTasksOnBothPhones() = runBlocking {
        assumeTasks()
        val (there, note) = a.data.edit {
            val shop = addSpace("Shop", 2)
            shop to addNote(me.pallino.data.Note(me.pallino.data.NoteId.new(), spaces.first().id, "Shelves", "Measure the wall"))
        }
        val task = a.data.edit { addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Buy the brackets", noteId = note.id)) }
        a.data.edit { addSubtask(task.id, me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Find the shop")) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(2, a.data.edit { moveNote(note.id, there) }!!.size)
        assertTrue(a.settle() >= 1)
        assertTrue(b.settle() >= 1)
        listOf(a, b).forEach { phone ->
            phone.data.edit {
                val shop = spaces.first { it.name == "Shop" }.id
                assertEquals(shop, note(note.id)!!.space)
                assertEquals(shop to note.id, tasks.first { it.id == task.id }.let { it.space to it.noteId })
                assertEquals(shop to task.id, tasks.first { it.title == "Find the shop" }.let { it.space to it.parentId })
            }
            assertEquals(SyncCheck.UpToDate, phone.sync.check())
        }
    }

    @Test fun aTaskCompletedOfflineArrivesAndADeletionGoesToTheOthersTrash() = runBlocking {
        assumeTasks()
        val t = a.data.edit { addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Water the plants")) }
        val old = a.data.edit { addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Old")) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        b.data.edit { setDone(t.id) }
        a.data.edit { deleteTask(old.id) }
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertTrue(a.task("Water the plants").done)
        assertTrue(b.data.edit { tasks.none { it.title == "Old" } && trash.any { e -> e.tasks.any { it.title == "Old" } } })
    }

    @Test fun aSubtaskWhoseParentWasDeletedElsewhereStaysWithoutAParent() = runBlocking {
        assumeTasks()
        val parent = a.data.edit { addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Move house")) }
        a.data.edit { addSubtask(parent.id, me.pallino.data.Task(me.pallino.data.TaskId.new(), spaces.first().id, "Boxes")) }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        b.data.edit { deleteTask(parent.id) }
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertTrue(a.settle() >= 1)
        assertEquals(null, a.task("Boxes").parentId)
        assertTrue(a.data.edit { tasks.none { it.title == "Move house" } })
        assertEquals(SyncCheck.UpToDate, a.sync.check())
    }

    @Test fun aPictureOfANoteGoesToTheSpaceAndComesToTheOtherPhone() = runBlocking {
        assumeTrue("the server doesn't keep pictures", (call("GET", "/v1/capabilities")["sync"] as? JsonObject)?.get("blobs")?.jsonPrimitive?.content == "true")
        val png = java.io.ByteArrayOutputStream().also {
            android.graphics.Bitmap.createBitmap(6, 4, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        val file = java.security.MessageDigest.getInstance("SHA-256").digest(png).joinToString("") { "%02x".format(it) } + ".png"
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertTrue(a.attachments.addFile(file, png))
        a.write("At the sea", me.pallino.logic.notes.imageLine(file, "Micio"))
        assertEquals(me.pallino.data.blobs.BlobTransfer.Done, a.blobs.transfer())
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        // the account had it before the note: nothing missing
        assertTrue(a.syncs.last().contains("\"blobs\":[{\"file\":\"$file\""))
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        val there = b.blobs.observePictures(listOf(file)).first().getValue(file)
        assertTrue(!there.here && there.width == 6 && there.height == 4)
        b.blobs.request(b.note("At the sea").space, listOf(file))
        assertEquals(me.pallino.data.blobs.BlobTransfer.Done, b.blobs.transfer())
        assertTrue(b.attachments.location(file).readBytes().contentEquals(png))
        assertTrue(b.blobs.observePictures(listOf(file)).first().getValue(file).here)
    }

    @Test fun aFirstConnectionWithManyTasksArrivesWhole() = runBlocking {
        assumeTasks()
        a.data.edit { val space = spaces.first().id; repeat(1200) { addTask(me.pallino.data.Task(me.pallino.data.TaskId.new(), space, "Task $it")) } }
        assertEquals(SyncSpacesResult.Synced, a.sync.sync())
        assertEquals(SyncSpacesResult.Synced, b.sync.sync())
        assertEquals(1200, b.data.edit { tasks.size })
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    /**
     * HTTP for these tests: on the JVM HttpURLConnection doesn't send PATCH (Android's does, and the app uses it), so
     * the JDK's own client stands in for it.
     */
    private class JdkTransport : HttpTransport {
        private val client = java.net.http.HttpClient.newHttpClient()
        override fun send(request: HttpRequest): me.pallino.data.remote.HttpResponse {
            val body = request.body?.let { java.net.http.HttpRequest.BodyPublishers.ofString(it) } ?: java.net.http.HttpRequest.BodyPublishers.noBody()
            val builder = java.net.http.HttpRequest.newBuilder(java.net.URI(request.url)).method(request.method, body)
            request.headers.forEach { (k, v) -> builder.header(k, v) }
            val answer = try {
                client.send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString())
            } catch (e: java.net.ConnectException) {
                throw java.io.IOException(e)
            }
            return me.pallino.data.remote.HttpResponse(answer.statusCode(), answer.body())
        }
    }
}

package cloud

import (
	"bytes"
	"strings"
)

// BlobRef is an image as a note's text declares it: the server does not read Markdown, so the client says which
// images the text uses, and how big they are, for who receives the note to keep their room before downloading.
type BlobRef struct {
	// File is the name the text refers to: the SHA-256 of the content in lowercase hex, a dot and the extension
	// ("3a7b…f0.webp"). ValidBlobFile says which names are accepted.
	File  string
	W, H  int   // pixels
	Bytes int64 // size of the file
}

// BlobInfo is an image a space holds.
type BlobInfo struct {
	SHA256 string // lowercase hex, 64 characters
	Bytes  int64
	Mime   string
}

// BlobTypes are the image types a space accepts, with the extensions a BlobRef may carry for each.
var BlobTypes = map[string][]string{
	"image/webp": {"webp"},
	"image/png":  {"png"},
	"image/jpeg": {"jpg", "jpeg"},
	"image/gif":  {"gif"},
}

// ValidBlobFile reports whether file is "<64 lowercase hex>.<extension of BlobTypes>", and returns the hash.
func ValidBlobFile(file string) (sha256 string, ok bool) {
	hash, ext, found := strings.Cut(file, ".")
	if !found || len(hash) != 64 || strings.Trim(hash, "0123456789abcdef") != "" {
		return "", false
	}
	for _, exts := range BlobTypes {
		for _, e := range exts {
			if e == ext {
				return hash, true
			}
		}
	}
	return "", false
}

// SniffBlobType returns the type of BlobTypes the first bytes of a file belong to (its magic number), or "" when
// it is none of them. A PUT whose Content-Type is not this is refused: the declared type alone is never trusted.
func SniffBlobType(head []byte) string {
	switch {
	case len(head) >= 12 && bytes.HasPrefix(head, []byte("RIFF")) && bytes.Equal(head[8:12], []byte("WEBP")):
		return "image/webp"
	case bytes.HasPrefix(head, []byte("\x89PNG\r\n\x1a\n")):
		return "image/png"
	case bytes.HasPrefix(head, []byte{0xff, 0xd8, 0xff}):
		return "image/jpeg"
	case bytes.HasPrefix(head, []byte("GIF87a")), bytes.HasPrefix(head, []byte("GIF89a")):
		return "image/gif"
	}
	return ""
}

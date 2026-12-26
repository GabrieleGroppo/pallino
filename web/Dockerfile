# Pallino Web's build in an image, for the server that serves it: cloud/deploy/compose.yaml runs it once before the
# API, with a volume at /web, and it puts the build there and exits (deploy/publish.sh). CI publishes it with each
# version of the server as ghcr.io/<owner>/pallino/web:X.Y.Z (README, «Immagine»).
#
# The shared Kotlin core comes already compiled (npm run core), as a build context of its own: no JDK in here.
#
#   npm run core
#   docker build --build-context core=../core/build/web -t pallino-web .
#   docker run --rm -v pallino-web-build:/web pallino-web
FROM node:22.23.5-alpine AS build
WORKDIR /src/web
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
COPY --from=core . /src/core/build/web
RUN PALLINO_CORE_READY=1 npm run build

FROM busybox:1.38.0
# The commit the build comes from, for the log of publish; empty in a local build.
ARG REVISION=""
ENV PALLINO_WEB_REVISION=$REVISION
COPY --from=build /src/web/build /srv/pallino-web
COPY deploy/publish.sh /usr/local/bin/publish
ENTRYPOINT ["publish"]

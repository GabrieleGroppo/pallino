# pallino-web's build in an image, for the server that serves it: pallino-cloud's deploy/compose.yaml runs it once
# before the API, with a volume at /web, and it puts the build there and exits (deploy/publish.sh). CI publishes it
# from main as ghcr.io/<owner>/pallino-web:sha-<commit> (README, «Immagine»).
#
#   docker build -t pallino-web .
#   docker run --rm -v pallino-web-build:/web pallino-web
FROM node:22.23.5-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM busybox:1.37.0
# The commit the build comes from, for the log of publish; empty in a local build.
ARG REVISION=""
ENV PALLINO_WEB_REVISION=$REVISION
COPY --from=build /src/build /srv/pallino-web
COPY deploy/publish.sh /usr/local/bin/publish
ENTRYPOINT ["publish"]

FROM golang:1.27.5-alpine AS build
# CI's run number, which the version carries as build metadata ("0.1.0+build.42"); empty in a local build.
ARG BUILD=""
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY . .
RUN ldflags="-X github.com/GabrieleGroppo/pallino/cloud/internal/version.Build=${BUILD}" \
    && CGO_ENABLED=0 go build -trimpath -ldflags "$ldflags" -o /out/api ./cmd/api \
    && CGO_ENABLED=0 go build -trimpath -o /out/migrate ./cmd/migrate \
    && CGO_ENABLED=0 go build -trimpath -o /out/create-user ./cmd/create-user

FROM alpine:3.25
RUN apk add --no-cache ca-certificates && adduser -D -u 10001 pallino \
    && mkdir -p /var/lib/pallino/blobs && chown -R pallino:pallino /var/lib/pallino && chmod 700 /var/lib/pallino/blobs
COPY --from=build /out/api /out/migrate /out/create-user /usr/local/bin/
USER pallino
# The images of notes (BLOB_DIR): the only place the API writes to, so the rest of the container can be read-only.
VOLUME /var/lib/pallino/blobs
EXPOSE 8080
ENTRYPOINT ["api"]

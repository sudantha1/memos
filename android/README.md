# Memos Android (v26.11.3)

A lightweight native Android client for a self-hosted [Memos](https://github.com/usememos/memos) server, targeting **Memos v26.11.3**.

## Stack

- Kotlin + Jetpack Compose (Material 3, dynamic color, light/dark)
- OkHttp 4 + Kotlinx Serialization (`ignoreUnknownKeys = true`, `encodeDefaults = false`)
- Jetpack DataStore Preferences (base URL, PAT, cached profile, theme)
- Min SDK 26 / Target SDK 35
- R8 minification + resource shrinking enabled for release

## Verified Memos v26.11.3 API (from proto / gRPC-Gateway)

The v26.11.3 REST surface is served under `/api/...` (the legacy `/api/v1/...` REST path returns **410 Gone**).  
Auth for the app uses a Personal Access Token (PAT, `memos_pat_...`):

```http
Authorization: Bearer <PERSONAL_ACCESS_TOKEN>
```

Source of truth inspected in this repo (`proto/api/*.proto`, `proto/gen/openapi.yaml`, `server/api/*`, `server/fileserver/*`):

| Feature | Method | Path | Notes |
|---|---|---|---|
| Verify token / current user | `GET` | `/api/auth/me` | Returns `GetCurrentUserResponse { user }` |
| Instance profile | `GET` | `/api/instance/profile` | Public; useful for version check |
| List memos | `GET` | `/api/memos` | Query: `pageSize`, `pageToken`, `state` (`NORMAL`/`ARCHIVED`), `orderBy` (e.g. `pinned desc, create_time desc`), `filter` (AIP-160 CEL) |
| Create memo | `POST` | `/api/memos` | Body = `Memo` (`body: "memo"`). Fields used: `content`, `visibility` (`PRIVATE`/`PROTECTED`/`PUBLIC`), `state` (`NORMAL`), `attachments` |
| Get memo | `GET` | `/api/memos/{memo}` | `{memo}` is the memo ID (last segment of `memos/{id}`) |
| Update memo | `PATCH` | `/api/memos/{memo}?updateMask=...` | Body = `Memo`. Verified `updateMask` paths: `content`, `visibility`, `space`, `pinned`, `state`, `create_time`, `update_time`, `location`, `attachments`, `relations` |
| Delete memo | `DELETE` | `/api/memos/{memo}` | Deletes memo and comment subtree |
| List memo attachments | `GET` | `/api/memos/{memo}/attachments` | Returns `ListMemoAttachmentsResponse { attachments }` |
| Set memo attachments | `PATCH` | `/api/memos/{memo}/attachments` | Body = `SetMemoAttachmentsRequest { name, attachments }` (full replacement) |
| Upsert reaction | `POST` | `/api/memos/{memo}/reactions` | Body = `UpsertMemoReactionRequest { reaction: { reactionType } }` (`body: "*"`) |
| Delete reaction | `DELETE` | `/api/memos/{memo}/reactions/{reaction}` | `{reaction}` is the reaction ID |
| Create attachment (inline) | `POST` | `/api/attachments` | Body = `Attachment` (`body: "attachment"`), supports base64 `content` |
| Upload attachment (chunked) | `POST` | `/api/attachments:upload` | Body = `UploadAttachmentRequest` (`spec` + `writeOffset` + `data` + `finishWrite`, then `upload_id` chunks). Server max chunk = 2 MiB |
| Get attachment metadata | `GET` | `/api/attachments/{attachment}` | Metadata only |
| Delete attachment | `DELETE` | `/api/attachments/{attachment}` | |
| Get user stats / tags | `GET` | `/api/users/{user}:getStats` | Returns `UserStats { tagCounts, totalMemoCount, ... }` |
| Get user | `GET` | `/api/users/{user}` | |

### Attachment binary / thumbnail URLs (verified)

The file server serves attachment bytes at:

- `/file/attachments/{uid}/{filename}` (full file)
- `/file/attachments/{uid}/{filename}?thumbnail=true` (thumbnail, supported image types)

(See `server/fileserver/fileserver.go` and `web/src/utils/attachment.ts`.)  
The Android client sends `Authorization: Bearer <PAT>` when loading/downloading attachments.

### Filter examples (AIP-160 CEL)

- Top-level memos: `parent == null`
- Search: `content.contains("keyword")`
- Tag: `tag in ["work"]`
- Pinned: `pinned == true`
- Combined: `(parent == null) && (content.contains("foo")) && (tag in ["work"])`

## App features

- Server URL + PAT onboarding with "Test connection" (`GET /api/auth/me`)
- Timeline feed (newest first, `pinned desc, create_time desc`) with infinite scroll (`nextPageToken`) and pull-to-refresh
- Debounced search (`content.contains(...)`), tag chips (`GET /api/users/{user}:getStats`), NORMAL/ARCHIVED tabs, pinned-only filter
- Create memo (bottom composer), visibility selector (`PRIVATE`/`PROTECTED`/`PUBLIC`)
- Edit content, pin/unpin, archive/restore, delete (with confirmation)
- Emoji reactions (upsert/delete)
- Image/file attachments: pick from device, chunked upload via `/api/attachments:upload`, preview images, download/open files
- Android share target (`ACTION_SEND` for `text/plain` and images)

## Build locally

```bash
cd android
# If gradle-wrapper.jar is missing, generate it once:
gradle wrapper --gradle-version 8.11.1
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

> Release signing falls back to the debug keystore when the release keystore env vars are not set, so local/CI builds work out of the box.

## Signed release APK via GitHub Actions

Workflow: `.github/workflows/build-release.yml`  
Triggers: push to `main`, `v*` tags, and manual `workflow_dispatch`.

### 1. Generate a release keystore

```bash
keytool -genkeypair \
  -v \
  -storetype PKCS12 \
  -keystore memos-release.jks \
  -alias memos \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

You will be prompted for a **keystore password** and a **key password** (you can use the same value).

### 2. Base64-encode the keystore

Linux:

```bash
base64 -w 0 memos-release.jks > memos-release.jks.base64
```

macOS:

```bash
base64 -b 0 -i memos-release.jks -o memos-release.jks.base64
```

Copy the single-line contents of `memos-release.jks.base64`.

### 3. Add GitHub repository secrets

In GitHub: **Settings → Secrets and variables → Actions → New repository secret**

| Secret name | Value |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | The base64 content of `memos-release.jks` (single line) |
| `KEYSTORE_PASSWORD` | The keystore password you chose |
| `KEY_ALIAS` | The alias you chose (e.g. `memos`) |
| `KEY_PASSWORD` | The key password you chose |

### 4. Build

Push to `main` or run the **Build Android Release APK** workflow manually from the Actions tab.  
The signed APK is uploaded as the `memos-android-release-apk` workflow artifact. On `v*` tag pushes it is also attached to the GitHub Release.

## Notes

- The app stores the PAT locally in Android DataStore (device-local). It is only sent to your configured Memos server as an `Authorization` header.
- For `http://` servers (e.g. `http://192.168.1.10:5230`) cleartext traffic is enabled in the manifest for self-hosted LAN use.
- The markdown renderer is intentionally lightweight (headings, lists, tasks, quotes, code fences, links, inline formatting, #tags).

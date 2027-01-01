# OpenManager v3.8.44.4: Fork release — fast China mirrors, auto slow-link switch & domestic download buttons

### 🔄 Self-update source switched to this fork
- Update checks (Releases API with ETag cache → Atom feed → list fallback) and APK downloads now point at **yizhidahaozi/OpenManager** instead of upstream uamo11/OpenManager.

### 🚀 China-friendly download acceleration
- **Mirrors first**: in-app updates try China accelerators before direct GitHub (direct GitHub remains the final fallback), so a slow/throttled GitHub connection never stalls the download.
- **Auto slow-link switch**: if the smoothed speed stays below 80 KB/s for 8 seconds (after an 8-second warm-up), the download automatically switches to the next line and resumes from the already downloaded bytes.
- Mirror order: **gh-proxy.com → ghproxy.net → gh-proxy.org → ghfast.top → gh.llkk.cc** (all configurable in `UpdateSourceConfig.kt`).
- **Release page & website**: each Release notes includes direct "⚡ 国内加速下载" links for both release and debug APKs; the website also has a "⚡ 国内加速" download button.

### 🛡️ Fork sync protection
- All fork customization lives in `UpdateSourceConfig.kt` (a file upstream does not have).
- A guard workflow (`protect-update-source.yml`) fails CI if an upstream sync ever overwrites the update source back to uamo11/OpenManager.

### 📦 Build info
- versionCode 287, versionName 3.8.44.4 (upstream Release 3.8.44 = code 283; fork stays above it so self-update always sees fork releases as newer).
- New in .4: mirror-first downloads + slow-link auto switch, domestic download buttons on the website and in Release notes.
- New in .3: update channel switch (`FORCE_UPDATE_CHANNEL`, default auto); new in .2: About page project/privacy links now point at this fork (author attribution kept).
- Includes everything from upstream 3.8.43 and 3.8.44 (LocalSend plugin, copy progress per file, 7z and clone fixes, etc.).

### 📥 正式版 vs 调试版 / Release vs Debug
| 文件 | 渠道 | 适合谁 |
|---|---|---|
| `OpenManager-v*-release.apk` | **正式版（推荐）** | 日常使用：稳定、经过优化、体积更小 |
| `OpenManager-v*-debug.apk` | 调试版 | 开发者/测试：未优化、体积更大、包含调试功能 |

- App 内「检查更新」会自动匹配渠道：正式渠道 App 下载正式版，调试渠道 App 下载调试版，不需要手动挑。
- 两个版本签名相同，可互相覆盖安装；SHA-256 见下方校验文件。

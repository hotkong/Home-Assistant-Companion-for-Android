# Home Assistant Companion for Android — 简体中文构建

本仓库是 [home-assistant/android](https://github.com/home-assistant/android) 的 fork，跟随上游 `main`，只做最小化的中文本地化定制，用于自用/家庭内部分发。

## 与上游的差异

- 提交了简体中文翻译（`common/src/main/res/values-zh-rCN/strings.xml`）与 `locales_config.xml`，构建时不再依赖 Lokalise 下载
- 语言列表仅保留 `en` 与 `zh-CN`（系统语言的其它语言会回退到英文）
- 使用仓库自有的签名密钥：密钥文件不入库，通过 GitHub Actions Secrets 注入
- **关闭了 full 版“Google Play 服务不可用”启动提示**：该提示仅是提醒（对应标志位没有其它消费方），华为等无 GMS 设备可正常使用
- **full 版在无 GMS 时回退系统定位**：一次性定位（`getLastLocation`）与后台位置更新（Android 11+ 的 `LocationManager` + `PendingIntent`）都会回退到平台实现，否则 `geocoded_location` 与设备跟踪一直是未知
- **地理编码地址更易读**：`geocoded_location` 的状态由中文 ROM 的「省市区…」改为「小区域→大区域、逗号分隔」（如 `西湖街道灵隐寺, 西湖区, 杭州市, 浙江省, 中国`），与 Home Assistant 其它逆地理编码风格一致；仅对中文地址生效，其它语言原样输出
- **支持 HTTPS 自签名证书**：内置自建服务器的自签 CA 作为额外信任锚（`app/src/main/res/raw/ha_self_signed_ca.pem`），证书链与主机名照常校验，不用在手机上装证书；`-PallowInsecureTls=true` 是应急开关（默认关闭，完全跳过校验）
- **不含**：第三方应用内更新器、Firebase / 统计上报、公众号推广物料、高德定位

## 两种构建

| APK | 包名 | 说明 |
| --- | --- | --- |
| `app-minimal-release.apk` | `io.homeassistant.companion.android.minimal` | **无 GMS 设备（华为/HarmonyOS）首选**：定位走系统 `LocationManager`，DEX 中无任何 Play Services 引用 |
| `app-full-release.apk` | `io.homeassistant.companion.android` | 定位走 GMS `FusedLocationProviderClient`、推送走 FCM；无 GMS 时定位不可用、推送自动退回持久连接 |

> full 版的“Google Play 服务不可用”启动提示已关闭。该标志位只被这条提示消费，关掉不影响其它逻辑；但 full 版在无 GMS 设备上的定位能力仍然缺失，建议这类设备直接用 minimal。

## 构建

CI 工作流：`.github/workflows/cn-release.yml`

- `workflow_dispatch`：构建 `:app:assembleFullRelease` 并上传 APK artifact
- push tag（如 `2026.1201.1`）：构建并自动发布 GitHub Release（附签名 APK），版本号取 tag 名

## 版本号

`versionName` 由 git tag 推出（构建用 [Reckon](https://github.com/ajoberstar/reckon)），**tag 名就是 APK 里显示的版本**：

| 格式 | 例子 | 含义 |
|---|---|---|
| `年.MMDD.当天第几次构建` | `2026.1201.1` | 2026-12-01 第 1 次构建 |
| 同上 | `2026.1201.2` | 2026-12-01 第 2 次构建 |
| 同上 | `2026.1205.1` | 2026-12-05 第 1 次构建 |

> 第三位是**当天序号**，不是日期的一部分；跨天从 1 重新开始。
> 早期 tag（`2026.11.29`…`2026.11.33`）是按「年月日」手写的，而 11 月没有 31/32/33 号，纯属沿用错误，已不再使用。

`versionCode` 由 CI 按 `YYMMDDHH` 生成（如 `26120105`），只用于判断能否覆盖升级；同一小时内发两次会撞号，隔一小时再发即可。

本地构建：需要 JDK 25 与 Android SDK 37（`compileSdk = 37.2`）。
`app/google-services.json` 可用上游的 `.github/mock-google-services.json` 占位；此时 FCM 推送不可用（国内网络本身也不可达，应用会退回持久连接模式）。

```bash
cp .github/mock-google-services.json app/google-services.json
KEYSTORE_PATH=/path/to/your.keystore \
KEYSTORE_PASSWORD=... KEYSTORE_ALIAS=... KEYSTORE_ALIAS_PASSWORD=... \
VERSION_CODE=26120105 \
./gradlew :app:assembleFullRelease
```

## 自签名证书（HTTPS）

本 fork 用的是**「只额外信任自己那张 CA」**，不是关校验：

- `app/src/main/res/raw/ha_self_signed_ca.pem` 内置了自建服务器的自签 CA（1Panel-CA，`SHA-256 D1:2B:15:9B…5872 38`，有效期至 2036-11-04），由 `network_security_config.xml` 作为额外信任锚引入
- 证书链**照常校验**，主机名也照常校验（证书 SAN 里带 `IP:47.100.183.138`，与访问地址一致）
- 只信任这一张 CA：中间人必须拿到该 CA 的私钥才能伪造服务器，而不是随便一张自签证书就能过
- OkHttp 与 WebView 共用这套信任锚（`network_security_config` 是应用级的）

替换 / 轮换证书时：

| 情况 | 需要做什么 |
|---|---|
| 同一张 1Panel-CA 重新签发服务器证书 | 只换服务器上的证书即可，**不用重打包** |
| 1Panel 重新生成了 CA（AKI 变化） | 替换 `ha_self_signed_ca.pem` 里的内容并重打包 |
| 换了域名 / IP | 证书 SAN 必须包含新地址，否则主机名校验会失败 |

### 当前这张 CA 的生命周期（2026-12-01）

| 项 | 值 |
|---|---|
| CA | `1Panel-CA`，`D1:2B:15:9B…5872 38`，2026-11-04 → **2036-11-04** |
| 服务器叶子 | `CN=47.100.183.138`，SAN `IP:47.100.183.138`，`08:E4:2F:95…4F:A8`，到 2036-11-04 |
| 面板自动续期 | **已关闭**——1Panel 的续期任务会用证书记录的 `caId` 那张 CA 重签，而该 `caId` 指向的是 2025 年的旧 CA（2035 过期），续出来本 App 不认 |
| 到期处理 | 2036 年前手工重签（或换 CA），届时按上表**重打包一次** |

> 反代侧（Host / X-Forwarded-Host 必须带 `:8443`）见 HA 工作区 `docs/运维/网络与内网穿透.md` §五。

应急开关（默认关闭，正常不该用）：

```bash
./gradlew :app:assembleFullRelease                              # 默认：校验证书链 + 主机名（只额外信任内置 CA）
./gradlew :app:assembleFullRelease -PallowInsecureTls=true      # 应急：完全跳过校验（信任任意证书、关闭主机名校验）
```

> ⚠️ `-PallowInsecureTls=true` 会让同网络内的中间人用任意证书冒充服务器并截获长期访问令牌，只用于救急排障。日常请保持默认。

## 安装与升级

- 当前发布：[`2026.1201.1`](https://github.com/hotkong/Home-Assistant-Companion-for-Android/releases/tag/2026.1201.1)（版本号规则见上）
- 包名：`io.homeassistant.companion.android`
- 与官方版/其它第三方构建的签名不同，**不能互相覆盖安装**；从旧版切换需要先卸载（会丢失本地配置，需重新登录）
- 同一把签名密钥的相邻版本可直接覆盖升级（`versionCode` 递增）

## 许可

Apache License 2.0。上游代码版权归 Home Assistant 项目及其贡献者所有；本 fork 的改动同样以 Apache-2.0 发布。本项目与 Home Assistant 官方无隶属关系。

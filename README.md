<div align="center">
  <br/>
  <img width="116" height="116" src="assets/branding/xmpro.png" alt="XMPro Logo">
  <h1>XMPro</h1>
  <p><strong>纯净、现代的喜马拉雅第三方 Android 客户端</strong></p>
  <p>基于 Kotlin · Jetpack Compose · Material 3 · AndroidX Media3 原生构建</p>

  <p>
    <a href="https://github.com/hunter8605/XMPro/releases/latest">
      <img src="https://img.shields.io/github/v/release/hunter8605/XMPro?style=for-the-badge&color=1A4D38&labelColor=0F2B1F&label=Release" alt="Latest Release">
    </a>
    <a href="https://github.com/hunter8605/XMPro/releases">
      <img src="https://img.shields.io/github/downloads/hunter8605/XMPro/total?style=for-the-badge&color=2E6F56&labelColor=0F2B1F&label=Downloads" alt="Total Downloads">
    </a>
    <a href="https://github.com/hunter8605/XMPro/actions/workflows/android.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/hunter8605/XMPro/android.yml?style=for-the-badge&labelColor=0F2B1F&label=CI" alt="Android CI">
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-AGPL--3.0--or--later-3B7A5E?style=for-the-badge&labelColor=0F2B1F" alt="License">
    </a>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Android-7.0%2B-1A4D38?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+">
    <img src="https://img.shields.io/badge/ABI-arm64--v8a-2E6F56?style=flat-square" alt="arm64-v8a">
    <img src="https://img.shields.io/badge/Kotlin-2.0.20-4B836B?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.0.20">
    <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-5D937B?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  </p>

  <p>
    <a href="#核心特性">核心特性</a> &nbsp;·&nbsp;
    <a href="#下载与安装">下载与安装</a> &nbsp;·&nbsp;
    <a href="#本地构建">本地构建</a> &nbsp;·&nbsp;
    <a href="#许可与致谢">许可与致谢</a>
  </p>
  <br/>
</div>

---

## 核心特性

<table width="100%">
  <tr>
    <td width="50%" valign="top">
      <h3>🧭 发现与浏览</h3>
      <ul>
        <li><b>居中气泡频道栏</b>：首页支持自定义频道增减与拖拽排序</li>
        <li><b>分类发现</b>：推荐与小说频道内置全部分类、子分类筛选及热门/最新排序</li>
        <li><b>官方榜单</b>：独立「榜单」频道，支持全品类 Top 100 排位徽章与无限滚动</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🎧 沉浸播放</h3>
      <ul>
        <li><b>后台与系统联动</b>：Media3 托管播放，锁屏与流体云完整支持上/下一集控制</li>
        <li><b>20 档实时 DSP 音效</b>：内置软件音效引擎，支持预设切换与强度实时调节</li>
        <li><b>智能跳过片头片尾</b>：接入官方推荐定位，手动模式支持 0–180 秒精确调节</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>💬 互动与选集</h3>
      <ul>
        <li><b>封面弹幕与全书书评</b>：播放页支持单集弹幕，评论面板可切换「本集 / 全书」与「热门 / 最新」</li>
        <li><b>百集分段选集</b>：长篇专辑按每 100 集分段展示，待播队列同步支持区间筛选</li>
        <li><b>灵活播控</b>：支持 0.5×–3.0× 倍速记忆、定时关闭与多档音质切换</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>📥 离线与书单</h3>
      <ul>
        <li><b>按专辑分组下载</b>：已下载内容自动归类，支持下载队列批量暂停、继续与清理</li>
        <li><b>四维独立书单</b>：听更新、订阅、历史、收藏独立维护（订阅不自动关注主播）</li>
        <li><b>书签与云同步</b>：支持任意位置添加书签，本地与云端播放进度自动取新续播</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>👤 账号与听时</h3>
      <ul>
        <li><b>多账号无缝切换</b>：支持多账号免重登一键切换，点击头像即可管理</li>
        <li><b>跨设备迁移</b>：支持 Cookie 导出导入，以及配置与书单备份恢复</li>
        <li><b>设备听时管理</b>：展示当前设备听时余额，支持福利任务与低余额自动领取</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>✨ 质感与更新</h3>
      <ul>
        <li><b>磨砂玻璃视觉</b>：苹果风半透明磨砂卡片配合沉浸式状态栏设计</li>
        <li><b>丰富主题</b>：支持 Android 12+ 动态取色、7 套内置主题、深色与 OLED 纯黑</li>
        <li><b>应用内安全更新</b>：自动检查新版并比对 <code>SHA256SUMS</code> 后调起安装</li>
      </ul>
    </td>
  </tr>
</table>

---

## 下载与安装

1. 前往 [**GitHub Releases**](https://github.com/hunter8605/XMPro/releases/latest) 下载最新版安装包：
   - `XMPro-<版本>-android-arm64-v8a.apk`
   - `SHA256SUMS`（校验文件）
2. 在 Android 设备上直接安装即可。

> [!NOTE]
> - **设备要求**：Android 7.0（API 24）及以上，仅支持 `arm64-v8a` 架构。
> - **无损覆盖升级**：`debug` 与 `release` 使用同一 `applicationId` 与签名，可直接覆盖升级并完整保留本地数据与登录状态。

---

## 本地构建

<details>
<summary><strong>点击展开开发环境、签名配置与源码结构说明</strong></summary>

<br/>

### 构建环境

| 项目 | 要求 |
| :--- | :--- |
| **JDK** | JDK 17（需配置 `JAVA_HOME`） |
| **Android SDK** | `compileSdk 35` / Build-Tools 35 |
| **Gradle** | 使用仓库自带 `android/gradlew`（Gradle 8.9 / AGP 8.7.3） |

### 签名配置

构建 APK 时需提供签名信息（四项缺一不可，可通过环境变量或已被忽略入库的 `android/keystore.properties` 配置）：

```properties
ANDROID_KEYSTORE_PATH=/path/to/release.jks
ANDROID_KEYSTORE_PASSWORD=...
ANDROID_KEY_ALIAS=...
ANDROID_KEY_PASSWORD=...
```

### 常用命令

```sh
# 运行单元测试（无需签名）
./android/gradlew -p android :app:testDebugUnitTest

# 构建 Debug / Release APK
./android/gradlew -p android :app:assembleDebug
./android/gradlew -p android :app:assembleRelease
```

产物输出路径：
- `android/app/build/outputs/apk/debug/app-debug.apk`
- `android/app/build/outputs/apk/release/app-release.apk`

### 源码结构

```text
android/app/src/main/kotlin/teikengstudio/xmpro/
├── api/       # 接口封装、签名与数据解析
├── data/      # 本地持久化、多账号与听时账本
├── download/  # 离线下载调度与任务管理
├── model/     # 领域数据模型
├── player/    # 播放控制与 DSP 音效处理
├── ui/        # Jetpack Compose 页面与 ViewModel
└── updater/   # 应用内更新检查、下载与校验
```

</details>

---

## 许可与致谢

本项目基于 [AGPL-3.0-or-later](LICENSE) 协议开源。

- [sld272/Ximalaya-Downloader-Next](https://github.com/sld272/Ximalaya-Downloader-Next) — 登录与签名算法参考
- 感谢 [LINUX DO](https://linux.do/) 社区提供的技术交流环境

> [!IMPORTANT]
> **免责声明**：本项目与喜马拉雅官方无任何关联，仅供个人学习与研究使用，请使用自有账号并遵守相关服务条款。

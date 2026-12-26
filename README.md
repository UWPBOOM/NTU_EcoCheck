> [!WARNING]
> **NTU EcoCheck 独立版已过时，宿舍电量查询已合并到 [NTU 课程表](https://github.com/UWPBOOM/NtuSchedule)。**
>
> 从 NTU 课程表 2.1.0 起，打开首页的 **☰ → 宿舍电量**，即可查询剩余电量、切换宿舍和查看历史记录。[下载最新版](https://github.com/UWPBOOM/NtuSchedule/releases/latest) · [查看使用指南](https://github.com/UWPBOOM/NtuSchedule/blob/master/docs/USAGE.md#宿舍电量)
>
> 两个应用可以同时安装。独立版的宿舍选择、账号和查询记录不会自动迁移。请在 NTU 课程表中重新选择宿舍并登录。卸载独立版前，请先保存需要的历史记录。

# NTU 电费查询 · EcoCheck 2.1.0

南通大学宿舍剩余电量查询工具，支持 Android 8.0 及以上版本。统一身份认证和多因子验证在可见的学校网页中完成。

## 2.1.0 的操作变化

- 「查询记录」从首页右上角的图标展开。点返回箭头或使用系统返回手势，页面会收回图标的位置，首页保留原来的滚动位置。
- 「选择宿舍」从按钮展开。选好校区或楼栋后，对应名称会移动到上方路径栏。点名称可回到那一级，继续之前的搜索和浏览。选好房间后，面板收回首页的宿舍行。
- 支持预测性返回的设备可边滑动边预览上一级，撤回手势继续当前操作。界面动效跟随系统动画时长设置。

## 独立版安装与升级（历史说明）

[查看独立版历史安装包和校验值](https://github.com/UWPBOOM/NTU_EcoCheck/releases/latest)

**已安装 2.0.1 正式版的用户可直接安装 `NTU-EcoCheck-2.1.0-release.apk`，无需卸载。** 2.1.0 沿用 2.0.1 的签名和应用包名 `com.ntu.electricity`，版本代码为 4。

从 1.0.0 或开发调试版升级时，由于签名不同，请先保存需要的查询记录，再卸载旧版。卸载会清除原应用的本地查询记录、宿舍、凭据和登录状态。独立预览版使用另一个包名，可与正式版共存。

<p>
  <img src="docs/screenshots/home.png" width="31%" alt="浅色首页和最近七次读数">
  <img src="docs/screenshots/home-dark.png" width="31%" alt="深色首页">
  <img src="docs/screenshots/history.png" width="31%" alt="按日期分组的历史查询">
</p>

截图由独立测试环境生成，读数为示例数据。

## 查询

1. 打开「选择宿舍」，依次选校区、楼栋和房间。楼栋和房间都能搜索。内置目录含 3 个校区、74 栋楼、11,607 个房间。
2. 点「查询电量」。默认打开学校手机版。可手动登录，或使用下方的账号自动填充。微信扫码、短信等验证方式以学校页面为准。
3. 回到学校缴费平台后，应用会进入宿舍电费页面，依次核对每一级的名称和编号，再读取新返回的剩余电量。无需输入缴费金额，应用不会发起付款。
4. 回到首页可看到原始精度的读数和更新时间。点宿舍行切换房间。当前宿舍有两次以上读数时，图表按查询顺序展示最近七次数据。刻度环只作装饰，图表的横向距离不代表实际经过时间。

右上角「查询记录」可以切换当前宿舍与全部宿舍。清空记录会删除本机所有宿舍的记录，需再次确认。「设置」提供主题配色和清除本应用登录状态的入口。深色模式跟随系统，Android 12 起可选系统动态配色。

## 账号自动填充

- 在「设置」或学校登录页点「账号自动填充」。填入学号或工号和密码，点「保存并启用」。也可以完全不保存，直接在学校网页操作。
- 在缴费平台跳转到学校的密码登录页时，应用会填入已保存的账号和密码。请确认后亲自点击「登录」并完成学校要求的验证。短信登录框、图形验证码和多因子验证不会自动填写或提交。
- 已填写其他账号或已输入密码时，应用会保留现有内容。更新密码后，在「设置 → 账号自动填充 → 更换账号或密码」重新保存。已打开的表单可从菜单重新开始。
- 「暂停填充」保留加密信息。「删除已存账号」清除保存的账号和密码。「清除登录状态」单独清除应用内学校网站的会话。与他人共用设备时，请同时清除已保存的账号、登录状态和查询记录。

## 查询遇到问题时

- 验证页面未正常显示时，先确认系统 WebView 已启用并更新。可在右上角菜单切换电脑版或重新开始。切换入口会重新打开网页，未完成的验证可能需要重做。
- 如果页面结构有变化，可在网页里打开「学生宿舍电费」，再点「继续查询」。当宿舍与选择不一致、读数格式异常或没有新结果时，应用会暂停并保留原记录。
- 可通过「学校缴费平台」在系统浏览器独立查询。浏览器会话与应用内 WebView 分开，浏览器里的查询不会自动写入应用历史。

## 数据和升级

登录有效期由学校决定。保存的账号和密码用 AES-GCM 加密，密钥由 [Android Keystore](https://developer.android.com/privacy-and-security/keystore) 管理。应用不会从网页回收密码或验证码，不导出 WebView Cookie。查询记录、已选宿舍和配色存在本机。

| 构建 | 应用 ID | 使用场景 |
| --- | --- | --- |
| preview | `com.ntu.electricity.preview` | 用本机构建环境的调试证书签名，启用 R8，可与原版共存，数据和登录彼此独立 |
| debug | `com.ntu.electricity` | 本地开发及模拟器调试 |
| release | `com.ntu.electricity` | 2.0.1 启用新签名，后续更新沿用这把密钥 |

同包名、同签名更新时沿用 Room v2 历史库、宿舍和配色。兼容逻辑在检测到旧版明文设置时，会把已记住的账号和密码转为加密保存，清理旧明文项。更换签名后重新安装不继承旧版数据。

## Windows 快速使用

- 已配置本地 `EcoVerify36` 模拟器的这台电脑上，可双击 `Start-EcoCheck.cmd`。它只打开指定模拟器和已安装的开发版，不重装、不清空数据。模拟器配置为 6 核、6144 MB 内存、硬件图形加速，以及外接键盘与软键盘同时可用。
- 双击 `Build-EcoCheck.cmd` 可运行单元测试并生成 `dist/NTU-EcoCheck-2.1.0-preview.apk`。脚本优先使用本机项目内已配置的工具，其他机器需先配置下方的开发环境。工具和模拟器数据未随源码分发。
- 正式版先运行 `Build-EcoCheck.cmd :app:testDebugUnitTest :app:assembleRelease`，再运行 `Sign-EcoCheck.cmd`。脚本会检查包名、版本、对齐和签名证书指纹，生成 `dist/NTU-EcoCheck-2.1.0-release.apk`。项目根目录旧的 `.jks` 和 `app/release` 中的旧包均不参与签名。

### 签名备份

新签名库位于项目同级目录 `NTU_EcoCheck-Signing`。本机通过当前 Windows 账户解锁 `LocalUnlock.dpapi`。**重装系统或换机前**，双击 `Backup-EcoCheck-Key.cmd`，根据 Android 开发工具的提示输入两次新的备份密码。在签名目录中找到 `EcoCheck-Portable-*.p12`，将它和密码分开妥善保存。不要将签名目录、备份或密码提交到版本库。仅复制本机的 DPAPI 文件无法保证换机后继续使用。

在新电脑上安装 JDK 17 和 Android Build Tools 37.0.0。将 `ECOCHECK_KEYSTORE` 环境变量指向便携备份的完整路径，再运行 `Sign-EcoCheck.cmd` 并在本机终端输入备份密码。签名别名为 `ecocheck-release`。新证书 SHA-256 指纹为 `818f43c8a56234d9afdc9b7176f182fafa2cfe61c5165b50fbb3d2ea95afb81c`。

## 开发与验证

使用 JDK 17、Android SDK Platform 37.2、Build Tools 37.0.0 和项目内的 Gradle Wrapper。可使用 Android Studio 打开项目，或设置 `ANDROID_HOME` 后在项目根目录执行下列命令。Windows 可将 `./gradlew` 换成 `.\gradlew.bat`。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assemblePreview
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:assembleRelease
```

在独立测试模拟器运行设备测试前，请把下方的 `emulator-5592` 替换成相应的测试设备序列号。测试使用内存数据库和本地网页，不需要学校账号。不要在存有个人记录的设备上安装测试包。

```sh
adb -s emulator-5592 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5592 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5592 shell am instrument -w com.ntu.electricity.test/androidx.test.runner.AndroidJUnitRunner
```

### 逐帧检查动效

安装上述测试包后，可单独运行下面的用例。它使用本地示例记录，按每帧 16 毫秒推进 Compose 时钟，依次展示选宿舍、打开记录、筛选当前宿舍和返回首页。常规测试不会保存这些画面。

```sh
adb -s emulator-5592 shell am instrument -w -e captureMotion true -e class "com.ntu.electricity.HomeFlowTest#pickingARoomAndReturningFromHistoryKeepsTheLastReading" com.ntu.electricity.test/androidx.test.runner.AndroidJUnitRunner
```

测试完成后可以在 Android Studio 的 Device Explorer 中打开调试包的 `cache/motion-*.png`。这些帧适合检查文字轨迹和层级交接。判断实际流畅度时，请在关闭截图采集的情况下运行预览版或正式版。

### 维护入口

- `ui/components/ContainerMotion.kt` 管理首页入口、面板展开和返回手势。`ui/screens/RoomPicker.kt` 管理选择层级、共享文字和各层的搜索及滚动状态。
- `portal/PortalPolicy.kt` 和 `portal/PortalClient.kt` 管理允许的主页面、HTTPS 跳转、暂停和错误处理。
- `data/local/LoginVault.kt` 负责加密、迁移和删除。只在统一认证的指定 HTTPS 登录地址和缴费服务匹配时，`portal/SchoolAutofill.kt` 与 `app/src/main/assets/login-fill.js` 通过单次网页消息通道填入可见的密码表单。
- `ui/screens/PortalScreen.kt` 用原生全高容器承载 WebView，确保学校使用视口高度布局的验证控件有显示空间。
- `app/src/main/assets/electricity.js` 仅在缴费平台运行，检查当前宿舍并等待电量格更新。新版网页出现变化时，先在 `PortalViewportTest` 添加对应的本地样例。
- `viewmodel/HomeViewModel.kt` 管理当前查询和本机记录。界面采用 Material 3 Expressive，分组控件参考 [Material 列表](https://m3.material.io/components/lists/overview) 与 [按钮组](https://m3.material.io/components/button-groups/overview)。

仅供南通大学校内使用。

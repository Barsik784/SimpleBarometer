# SimpleBarometer

一款支持实时图表的开源 Android 气压记录器。

## 功能

- 从设备的压力传感器读取大气压力。
- 在记录过程中持续采集传感器读数。
- 每 5 秒计算一次平均气压值。
- 将测量数据存储在本地。
- 显示实时更新的气压图表。
- 支持多种图表时间窗口和水平缩放。
- 将记录的测量数据导出为 CSV 文件。
- 通过前台服务支持后台记录。

## 系统要求

- 配备气压传感器（气压计）的 Android 设备。
- Android 8.0（API 26）或更高版本。
- Android SDK 及兼容的 JDK。
- Gradle。

## 构建

克隆代码库并运行：

    gradle assembleDebug

调试版 APK 将生成在以下路径下：

    app/build/outputs/apk/debug/

若要生成发布版：

    gradle assembleRelease

发布版签名必须单独配置。请勿将签名密钥
或密码提交到代码库。

## 数据与隐私

测量数据由应用程序本地存储。

发布前，请审查 Android 清单文件和应用程序源代码，以验证所有
权限、数据流以及后台服务行为。

## 许可

SimpleBarometer 源代码采用 MIT 许可协议。
请参阅 [LICENSE](LICENSE) 和 [NOTICE](NOTICE)。

第三方库、工具和资源仍保留其各自的许可协议。

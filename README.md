# 驽马 · Numa

驽马是一款 Android 时间统计和学习笔记应用，支持手机和平板。

- 按指定日期、本周、本月或今年查看前台时长、日均值和应用分布。
- 屏幕时间会合并重叠的使用区间。应用明细单独累计各应用时长，打开次数根据前台事件估算。
- 知识库按创建时间保存笔记。时间页可手动导出和合并 JSON 文件，其中包含个人记录。

## 本地构建

使用 JDK 17、Android SDK 36 和 Build Tools 36.0.0。将 SDK 路径写入本机的 local.properties 或设置 ANDROID_HOME。

```sh
./gradlew testDebugUnitTest assembleDebug
```

在已配置 ARM64 工具的平板 Ubuntu 环境中使用 `./build-local.sh testDebugUnitTest assembleDebug`。

测试版包名为 `com.numa.study.preview`，APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。更新已安装的测试版需要使用相同的签名密钥。

# 网易云锁屏高清封面 1.1

目标环境：网易云音乐 9.6.35、一加 PJZ110（ColorOS 17 / Android 17）、LSPosed 2.2.2。模块不改 SystemUI，也不改播放控制或锁屏上下缘的虚化。

安装 `LockArtHD-1.1.apk`，在 LSPosed 启用模块并只勾选「网易云音乐」。彻底停止并重新打开网易云，换一首歌触发封面刷新，再用同一首歌进锁屏对比。停用模块并重启网易云即可还原。

网易云的媒体会话单独请求缩略图，并额外按位图字节数缩放。模块只在这两条媒体会话封面路径中把方形封面的请求目标提高到 1280 px，并提高对应的位图预算。沿用网易云原有封面加载逻辑和 ColorOS 的背景绘制；真实清晰度仍取决于图片源和系统的媒体会话上限。网易云版本不符时不安装钩子。

1.1 在两条媒体会话封面真正提交给图片加载器时调整请求，并用 LSPosed 的方法去优化避免已内联的调用绕过钩子。LSPosed 日志中 `LockArtHD` 只记录请求目标、解码尺寸和提交尺寸，不记录歌曲名或封面 URL。

### 从源码构建

依赖 JDK 17、Android SDK 34 的 `android.jar`、Android Build Tools（`aapt`、`d8`、`zipalign`、`apksigner`）、Xposed API 82 `api-82.jar` 和 Python 3。`XPOSED_JAR` 指向 API jar，`ANDROID_JAR` 指向 SDK jar，`KEYSTORE` 指向你自己的签名密钥库。进入含 `AndroidManifest.xml` 的模块源码目录后执行：

```sh
mkdir -p out/classes out/dex
javac --release 8 -cp "$ANDROID_JAR:$XPOSED_JAR" -d out/classes src/dev/lockart/cloud/*.java
d8 --min-api 28 --lib "$ANDROID_JAR" --classpath "$XPOSED_JAR" \
  --output out/dex out/classes/dev/lockart/cloud/*.class
aapt package -f -0 arsc -M AndroidManifest.xml -A assets -S res -I "$ANDROID_JAR" -F out/unsigned.apk
python3 -c 'from zipfile import ZipFile; ZipFile("out/unsigned.apk", "a").write("out/dex/classes.dex", "classes.dex")'
zipalign -f 4 out/unsigned.apk out/aligned.apk
apksigner sign --ks "$KEYSTORE" --out out/LockArtHD-1.1.apk out/aligned.apk
```

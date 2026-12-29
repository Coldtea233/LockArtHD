# LoackArtHD 1.1

**目标环境：** 网易云音乐 9.6.35、一加 PJZ110（ColorOS 17 / Android 17）、LSPosed 2.2.2

安装 `LockArtHD-1.1.apk`，在 LSPosed 中启用模块，仅勾选「网易云音乐」，强行停止并重新打开网易云，切换歌曲触发封面刷新
<img width="1440" height="3168" alt="Screenshot_2026-12-28-20-09-48-12" src="https://github.com/user-attachments/assets/d7a1c3b5-b243-44ca-8286-d32e0fea9458" />
<img width="1440" height="3168" alt="Screenshot_2026-12-29-19-50-43-36" src="https://github.com/user-attachments/assets/9418e93f-f921-4801-b67c-ef7c1cf10b78" />
网易云音乐会单独请求媒体会话封面，并根据位图字节数进行二次缩放。模块仅调整这两条封面加载路径，将方形封面请求目标提高至 1280 px，同时提高位图预算。保留网易云原有加载逻辑和 ColorOS 背景绘制，不修改 SystemUI、播放控制及锁屏上下缘虚化。实际清晰度仍取决于图片源和系统限制

**1.1** 在封面请求实际提交给图片加载器时调整参数，通过 LSPosed 方法优化避免内联调用绕过钩子。网易云版本不匹配时不安装钩子

LSPosed 日志中的 `LockArtHD` 仅记录请求目标、解码尺寸和提交尺寸，不记录歌曲名或封面 URL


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

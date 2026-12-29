package dev.lockart.cloud;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.os.Message;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public final class CoverHook implements IXposedHookLoadPackage {
    private static final String CLOUD = "com.netease.cloudmusic";
    private static final String VERSION = "9.6.35";
    private static final String TAG = "LockArtHD: ";
    private static final int SIZE = 1280;
    private static final long ART_BYTES = 4L * SIZE * SIZE;
    private final ThreadLocal<Boolean> decoding = new ThreadLocal<>();

    @Override
    public void handleLoadPackage(LoadPackageParam lp) throws Throwable {
        if (!CLOUD.equals(lp.packageName) || !CLOUD.equals(lp.processName) || !lp.isFirstApplication) return;
        Method attach = Application.class.getDeclaredMethod("attach", Context.class);
        XposedBridge.hookMethod(attach, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                Context context = (Context) p.args[0];
                if (!CLOUD.equals(context.getPackageName())) return;
                try {
                    String version = context.getPackageManager().getPackageInfo(CLOUD, 0).versionName;
                    if (!VERSION.equals(version)) {
                        XposedBridge.log(TAG + "skip unsupported NetEase version " + version);
                        return;
                    }
                    install(context.getClassLoader());
                    XposedBridge.log(TAG + "1.1 installed for NetEase " + version);
                } catch (Exception | LinkageError e) {
                    XposedBridge.log(TAG + "not installed: " + e);
                }
            }
        });
    }

    private void install(ClassLoader loader) throws ReflectiveOperationException {
        Method handler = method(loader, "tl0.t", "handleMessage", Message.class);
        Method alt = method(loader, "tl0.v", "f", String.class);
        Class<?> listener = loader.loadClass("org.xjy.android.novaimageloader.drawee.controller.NovaControllerListener");
        Class<?> mainArt = loader.loadClass("tl0.t$f");
        Class<?> altArt = loader.loadClass("tl0.v$a");
        Method fetch = method(loader, CLOUD + ".utils.nh", "B", String.class, String.class, listener, Executor.class);
        Method resize = method(loader, CLOUD + ".utils.g8", "y", String.class, int.class, int.class, int.class);
        Method scale = method(loader, CLOUD + ".utils.n1", "v", Bitmap.class, long.class);
        Class<?> factory = loader.loadClass("com.facebook.imagepipeline.bitmaps.PlatformBitmapFactory");
        Class<?> executors = loader.loadClass("com.facebook.imagepipeline.core.ExecutorSupplier");
        Method mainDecode = mainArt.getDeclaredMethod("onFinalBitmapSet", Bitmap.class, factory, executors);
        Method altDecode = altArt.getDeclaredMethod("onFinalBitmapSet", Bitmap.class, factory, executors);
        Method publish = MediaSession.class.getDeclaredMethod("setMetadata", MediaMetadata.class);
        resize.setAccessible(true);

        // These callers may contain inlined copies of the actual hook targets.
        Method deoptimize = XposedBridge.class.getMethod("deoptimizeMethod", Member.class);
        for (Method caller : new Method[] {handler, alt, mainDecode, altDecode}) {
            deoptimize.invoke(null, caller);
        }

        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            hooks.add(XposedBridge.hookMethod(fetch, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) throws ReflectiveOperationException {
                    if (!mainArt.isInstance(p.args[2]) && !altArt.isInstance(p.args[2])) return;
                    // Both strings already went through NetEase's URL builder. Change the thumbnail
                    // it put in the request, leaving local files and other URLs alone.
                    boolean changed = false;
                    for (int i = 0; i < 2; i++) {
                        String original = (String) p.args[i];
                        String base = CoverUrl.original(original);
                        if (base == null) continue;
                        String hd = (String) resize.invoke(null, base, SIZE, SIZE, 95);
                        if (hd != null && !hd.equals(base) && !hd.equals(original)) {
                            p.args[i] = hd;
                            changed = true;
                        }
                    }
                    if (changed) XposedBridge.log(TAG + "requested " + SIZE + "px cover");
                }
            }));
            hooks.add(XposedBridge.hookMethod(scale, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (Boolean.TRUE.equals(decoding.get())) {
                        p.args[1] = Math.max((Long) p.args[1], ART_BYTES);
                    }
                }
            }));
            XC_MethodHook decodeHook = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    p.setObjectExtra("lockart.previous", decoding.get());
                    decoding.set(true);
                    if (p.args[0] instanceof Bitmap) {
                        Bitmap art = (Bitmap) p.args[0];
                        XposedBridge.log(TAG + "decoded " + art.getWidth() + "x" + art.getHeight());
                    }
                }

                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Boolean previous = (Boolean) p.getObjectExtra("lockart.previous");
                    if (previous == null) decoding.remove();
                    else decoding.set(previous);
                }
            };
            hooks.add(XposedBridge.hookMethod(mainDecode, decodeHook));
            hooks.add(XposedBridge.hookMethod(altDecode, decodeHook));
            hooks.add(XposedBridge.hookMethod(publish, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!Boolean.TRUE.equals(decoding.get()) || p.hasThrowable()) return;
                    MediaMetadata metadata = (MediaMetadata) p.args[0];
                    Bitmap art = metadata == null ? null : metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
                    if (art != null) {
                        XposedBridge.log(TAG + "submitted " + art.getWidth() + "x" + art.getHeight() + " to MediaSession");
                    }
                }
            }));
        } catch (RuntimeException | LinkageError e) {
            for (XC_MethodHook.Unhook hook : hooks) hook.unhook();
            throw e;
        }
    }

    private static Method method(ClassLoader loader, String owner, String name, Class<?>... types)
            throws ReflectiveOperationException {
        return loader.loadClass(owner).getDeclaredMethod(name, types);
    }
}

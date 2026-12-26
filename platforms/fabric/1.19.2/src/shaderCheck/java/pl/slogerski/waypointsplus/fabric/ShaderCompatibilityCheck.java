package pl.slogerski.waypointsplus.fabric;

import org.joml.Matrix4f;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.DataInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

public final class ShaderCompatibilityCheck {
    private static final String PACKAGE = "pl.slogerski.waypointsplus.fabric.";

    private ShaderCompatibilityCheck() { }

    public static void main(String[] args) throws Exception {
        checkOptifine(false, true, true);
        checkOptifine(true, true, true);
        checkOptifine(true, false, false);
        checkOptifine(true, true, false);
        checkIris("net.irisshaders.iris.api.v0.IrisApi");
        checkIris("net.coderbot.iris.api.v0.IrisApi");
        checkMatrices();
        if (args.length != 0) checkHooks(Path.of(args[0]));
        System.out.println("Shader compatibility checks passed");
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Legacy shader compatibility regression");
    }

    private static ClassWriter type(String name) {
        var out = new ClassWriter(0);
        out.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name.replace('.', '/'), null, "java/lang/Object", null);
        return out;
    }

    private static byte[] config(boolean compatible) {
        var out = type("net.optifine.Config");
        out.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "enabled", "Z", null, null).visitEnd();
        if (compatible) {
            var method = out.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "isShaders", "()Z", null, null);
            method.visitCode();
            method.visitFieldInsn(Opcodes.GETSTATIC, "net/optifine/Config", "enabled", "Z");
            method.visitInsn(Opcodes.IRETURN);
            method.visitMaxs(1, 0);
            method.visitEnd();
        }
        out.visitEnd();
        return out.toByteArray();
    }

    private static byte[] shaders(boolean compatible) {
        var out = type("net.optifine.shaders.Shaders");
        if (compatible) out.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "isShadowPass", "Z", null, null).visitEnd();
        out.visitEnd();
        return out.toByteArray();
    }

    private static ClassLoader loader(String support, Map<String, byte[]> definitions) throws Exception {
        try (var input = ShaderCompatibilityCheck.class.getResourceAsStream("/" + PACKAGE.replace('.', '/') + support + ".class")) {
            definitions.put(PACKAGE + support, input.readAllBytes());
        }
        return new ClassLoader(ShaderCompatibilityCheck.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!definitions.containsKey(name)) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> type = findLoadedClass(name);
                    if (type == null) {
                        byte[] bytes = definitions.get(name);
                        type = defineClass(name, bytes, 0, bytes.length);
                    }
                    if (resolve) resolveClass(type);
                    return type;
                }
            }
        };
    }

    private static boolean call(Class<?> type, String method) throws Exception {
        var target = type.getDeclaredMethod(method);
        target.setAccessible(true);
        return (boolean) target.invoke(null);
    }

    private static void checkOptifine(boolean present, boolean config, boolean shadows) throws Exception {
        var definitions = new HashMap<String, byte[]>();
        if (present) {
            definitions.put("net.optifine.Config", config(config));
            definitions.put("net.optifine.shaders.Shaders", shaders(shadows));
        }
        ClassLoader loader = loader("OptifineSupport", definitions);
        Class<?> support = loader.loadClass(PACKAGE + "OptifineSupport");
        var initialize = support.getDeclaredMethod("initialize", boolean.class);
        initialize.setAccessible(true);
        initialize.invoke(null, present);
        require(!call(support, "active") && !call(support, "shadowPass"));
        if (!present) return;
        var enabled = loader.loadClass("net.optifine.Config").getField("enabled");
        enabled.setBoolean(null, true);
        boolean compatible = config && shadows;
        require(call(support, "active") == compatible);
        if (!compatible) {
            require(!call(support, "active") && !call(support, "shadowPass"));
            return;
        }
        var shadow = loader.loadClass("net.optifine.shaders.Shaders").getField("isShadowPass");
        shadow.setBoolean(null, true);
        require(call(support, "shadowPass"));
        shadow.setBoolean(null, false);
        require(!call(support, "shadowPass") && call(support, "active"));
        enabled.setBoolean(null, false);
        require(!call(support, "active"));
        enabled.setBoolean(null, true);
        require(call(support, "active"));
    }

    private static byte[] irisApi(String name) {
        var out = type(name);
        String owner = name.replace('.', '/');
        for (String field : new String[] {"enabled", "shadow"}) {
            out.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, field, "Z", null, null).visitEnd();
        }
        var constructor = out.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
        var instance = out.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "getInstance", "()L" + owner + ";", null, null);
        instance.visitCode();
        instance.visitTypeInsn(Opcodes.NEW, owner);
        instance.visitInsn(Opcodes.DUP);
        instance.visitMethodInsn(Opcodes.INVOKESPECIAL, owner, "<init>", "()V", false);
        instance.visitInsn(Opcodes.ARETURN);
        instance.visitMaxs(2, 0);
        instance.visitEnd();
        for (String method : new String[] {"isShaderPackInUse", "isRenderingShadowPass"}) {
            var getter = out.visitMethod(Opcodes.ACC_PUBLIC, method, "()Z", null, null);
            getter.visitCode();
            getter.visitFieldInsn(Opcodes.GETSTATIC, owner, method.equals("isShaderPackInUse") ? "enabled" : "shadow", "Z");
            getter.visitInsn(Opcodes.IRETURN);
            getter.visitMaxs(1, 1);
            getter.visitEnd();
        }
        out.visitEnd();
        return out.toByteArray();
    }

    private static void checkIris(String name) throws Exception {
        var definitions = new HashMap<String, byte[]>();
        definitions.put(name, irisApi(name));
        ClassLoader loader = loader("IrisSupport", definitions);
        Class<?> support = loader.loadClass(PACKAGE + "IrisSupport");
        var installed = support.getDeclaredField("installed");
        installed.setAccessible(true);
        installed.setBoolean(null, true);
        Class<?> api = loader.loadClass(name);
        require(!call(support, "active"));
        api.getField("enabled").setBoolean(null, true);
        require(call(support, "active") && !call(support, "shadowPass"));
        api.getField("shadow").setBoolean(null, true);
        require(call(support, "shadowPass"));
        api.getField("enabled").setBoolean(null, false);
        require(!call(support, "active"));
    }

    private static void checkMatrices() {
        for (int yaw = -180; yaw <= 180; yaw += 15) {
            for (int pitch = -90; pitch <= 90; pitch += 15) {
                Matrix4f expected = new Matrix4f().rotateX((float) Math.toRadians(pitch))
                        .rotateY((float) Math.toRadians(yaw)).translate(13.5f, -23.25f, 64.5f);
                var actual = new Matrix4f(PresetMatrices.read(PresetMatrices.write(expected)));
                require(expected.equals(actual, 0.00001f));
            }
        }
    }

    private static void checkHooks(Path cache) throws Exception {
        try (var input = new DataInputStream(new GZIPInputStream(Files.newInputStream(cache)))) {
            require(input.readChar() == 'E');
            input.readLong();
            input.skipNBytes(input.readInt());
            int count = input.readInt();
            for (int i = 0; i < count; i++) {
                String name = new String(input.readNBytes(input.readInt()), StandardCharsets.UTF_8);
                byte[] bytes = input.readNBytes(input.readInt());
                if (!name.equals("net/minecraft/class_757")) continue;
                var type = new ClassNode();
                new ClassReader(bytes).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                boolean world = false, markers = false;
                for (var method : type.methods) {
                    for (var instruction : method.instructions) {
                        if (!(instruction instanceof MethodInsnNode call)) continue;
                        if (call.owner.equals("net/minecraft/class_761") && call.desc.equals(
                                "(Lnet/minecraft/class_4587;FJZLnet/minecraft/class_4184;Lnet/minecraft/class_757;Lnet/minecraft/class_765;Lnet/minecraft/class_1159;)V")) world = true;
                        if (call.owner.equals(type.name) && call.desc.equals("(FJLnet/minecraft/class_4587;)V")) markers = true;
                    }
                }
                require(world && markers);
                System.out.println("OptiFine render hooks verified");
                return;
            }
            throw new AssertionError("Game renderer absent from OptiFine cache");
        }
    }
}

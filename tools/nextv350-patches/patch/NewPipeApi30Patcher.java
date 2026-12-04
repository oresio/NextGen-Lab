import org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.jar.*;

public final class NewPipeApi30Patcher {
    private static int patched;
    public static void main(String[] args) throws Exception {
        Path jar = Paths.get(args[0]);
        Path temp = jar.resolveSibling(jar.getFileName().toString() + ".api30.tmp");
        try (JarFile input = new JarFile(jar.toFile());
             JarOutputStream output = new JarOutputStream(Files.newOutputStream(temp))) {
            java.util.Enumeration<JarEntry> entries = input.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                byte[] bytes;
                try (InputStream stream = input.getInputStream(entry)) { bytes = readAll(stream); }
                if (entry.getName().endsWith(".class")) bytes = patchClass(bytes);
                JarEntry copy = new JarEntry(entry.getName());
                copy.setTime(entry.getTime());
                output.putNextEntry(copy); output.write(bytes); output.closeEntry();
            }
        }
        if (patched == 0) {
            Files.deleteIfExists(temp);
            throw new IllegalStateException("No Android-incompatible Charset overloads found");
        }
        Files.move(temp, jar, StandardCopyOption.REPLACE_EXISTING);
        System.out.println("Android 11 compatibility patch rewrote " + patched + " URLDecoder/URLEncoder/String.isBlank calls");
    }
    private static byte[] patchClass(byte[] input) {
        ClassReader reader = new ClassReader(input);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor delegate = super.visitMethod(access, name, desc, sig, ex);
                return new MethodVisitor(Opcodes.ASM9, delegate) {
                    @Override public void visitMethodInsn(int opcode, String owner, String method, String desc, boolean itf) {
                        if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("java/lang/String")
                                && method.equals("isBlank") && desc.equals("()Z")) {
                            // String.isBlank is not available on the Fire OS 8 / API 30 runtime.
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "trim", "()Ljava/lang/String;", false);
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "isEmpty", "()Z", false);
                            patched++;
                            return;
                        }
                        boolean target = (owner.equals("java/net/URLDecoder") && method.equals("decode"))
                                || (owner.equals("java/net/URLEncoder") && method.equals("encode"));
                        String oldDesc = "(Ljava/lang/String;Ljava/nio/charset/Charset;)Ljava/lang/String;";
                        if (opcode == Opcodes.INVOKESTATIC && target && desc.equals(oldDesc)) {
                            super.visitInsn(Opcodes.POP);
                            super.visitLdcInsn("UTF-8");
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, owner, method,
                                    "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
                            patched++;
                        } else super.visitMethodInsn(opcode, owner, method, desc, itf);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        return out.toByteArray();
    }
}
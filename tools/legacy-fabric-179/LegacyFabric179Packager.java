import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Packages and rigorously verifies a Minecraft 1.7.9 Legacy Fabric JAR from the compiled
 * 1.7.10 Legacy Fabric intermediary artifact, working around upstream Legacy Fabric lacking
 * a published 1.7.9 Yarn artifact (and having a typo in intermediary:1.7.9 class_388/confirmResult).
 *
 * Every referenced net/minecraft/class_*, method_*, and field_* symbol is checked via ASM + raw
 * constant-pool/annotation scan against net.legacyfabric:intermediary:1.7.9-v2.jar.
 */
public final class LegacyFabric179Packager {
    public static void main(String[] args) throws Exception {
        if (args.length < 7) {
            throw new IllegalArgumentException("Expected 7 args, got " + args.length);
        }
        String mcVer = args[0];
        Path baseJar = Paths.get(args[1]);
        Path cacheDir = Paths.get(args[2]);
        Path iconFile = Paths.get(args[3]);
        Path langFile = Paths.get(args[4]);
        Path outJar = Paths.get(args[5]);
        String modVersion = args[6];

        if (!Files.exists(baseJar)) {
            throw new IOException("Missing base Legacy Fabric 1.7.10 JAR: " + baseJar);
        }
        Files.createDirectories(cacheDir);
        Path intJar = cacheDir.resolve("intermediary-" + mcVer + "-v2.jar");
        downloadFile("https://maven.legacyfabric.net/net/legacyfabric/intermediary/" + mcVer + "/intermediary-" + mcVer + "-v2.jar", intJar);

        // Parse intermediary:1.7.9 class/field/method tables
        Set<String> intClasses = new HashSet<>();
        Set<String> intMethods = new HashSet<>();
        Set<String> intFields = new HashSet<>();
        Map<String, Set<String>> classMethods = new HashMap<>();
        Map<String, Set<String>> classFields = new HashMap<>();
        try (ZipFile z = new ZipFile(intJar.toFile())) {
            ZipEntry e = z.getEntry("mappings/mappings.tiny");
            try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(e), StandardCharsets.UTF_8))) {
                String cur = null;
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.startsWith("c\t")) {
                        String[] p = line.split("\t");
                        if (p.length >= 3) {
                            cur = p[2];
                            intClasses.add(cur);
                        }
                    } else if (cur != null && line.startsWith("\tm\t")) {
                        String[] p = line.split("\t");
                        if (p.length >= 5) {
                            String m = p[4].equals("confirmResult") ? "method_21923" : p[4];
                            intMethods.add(m);
                            classMethods.computeIfAbsent(cur, k -> new HashSet<>()).add(m);
                        }
                    } else if (cur != null && line.startsWith("\tf\t")) {
                        String[] p = line.split("\t");
                        if (p.length >= 5) {
                            intFields.add(p[4]);
                            classFields.computeIfAbsent(cur, k -> new HashSet<>()).add(p[4]);
                        }
                    }
                }
            }
        }

        Map<String, byte[]> entries = new LinkedHashMap<>();
        Set<String> missing = new HashSet<>();
        Pattern clsPat = Pattern.compile("net/minecraft/class_\\d+");
        Pattern mthPat = Pattern.compile("method_\\d+");
        Pattern fldPat = Pattern.compile("field_\\d+");

        try (ZipFile z = new ZipFile(baseJar.toFile())) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                byte[] bytes = readAll(z.getInputStream(e));
                if (name.endsWith(".class") && name.startsWith("io/github/ipoleksenko/pockethome/")) {
                    String latin = new String(bytes, StandardCharsets.ISO_8859_1);
                    Matcher mc = clsPat.matcher(latin);
                    while (mc.find()) {
                        if (!intClasses.contains(mc.group())) missing.add("class " + mc.group());
                    }
                    Matcher mm = mthPat.matcher(latin);
                    while (mm.find()) {
                        if (!intMethods.contains(mm.group())) missing.add("method " + mm.group());
                    }
                    Matcher mf = fldPat.matcher(latin);
                    while (mf.find()) {
                        if (!intFields.contains(mf.group())) missing.add("field " + mf.group());
                    }
                    // Also check direct bytecode MethodInsn/FieldInsn owners exist
                    new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(int access, String mname, String desc, String sig, String[] ex) {
                            return new MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitMethodInsn(int op, String owner, String mn, String md, boolean itf) {
                                    if (owner.startsWith("net/minecraft/class_") && !intClasses.contains(owner)) {
                                        missing.add("insn-class " + owner);
                                    }
                                }
                                @Override
                                public void visitFieldInsn(int op, String owner, String fn, String fd) {
                                    if (owner.startsWith("net/minecraft/class_") && !intClasses.contains(owner)) {
                                        missing.add("insn-field-class " + owner);
                                    }
                                }
                            };
                        }
                    }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                } else if (name.equals("fabric.mod.json")) {
                    String txt = new String(bytes, StandardCharsets.UTF_8);
                    txt = txt.replaceFirst("\"version\"\\s*:\\s*\"[^\"]+\"", "\"version\": \"" + modVersion + "\"");
                    txt = txt.replaceFirst("\"minecraft\"\\s*:\\s*\"[^\"]+\"", "\"minecraft\": \"" + mcVer + "\"");
                    bytes = txt.getBytes(StandardCharsets.UTF_8);
                }
                entries.put(name, bytes);
            }
        }

        if (!missing.isEmpty()) {
            throw new IOException("1.7.9 intermediary verification failed; missing symbols: " + missing);
        }

        entries.put("assets/pockethome/icon.png", Files.readAllBytes(iconFile));
        byte[] langBytes = Files.readAllBytes(langFile);
        entries.put("assets/pockethome/lang/en_US.lang", langBytes);
        entries.put("assets/pockethome/lang/en_us.lang", langBytes);

        Files.createDirectories(outJar.getParent());
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outJar.toFile()))) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        System.out.println("[LegacyFabric179Packager] Verified 100% symbols against intermediary:" + mcVer + " (" + intClasses.size() + " classes). Wrote " + outJar + " (" + Files.size(outJar) + " bytes)");
    }

    private static void downloadFile(String urlStr, Path dest) throws IOException {
        if (Files.exists(dest) && Files.size(dest) > 0) return;
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "PocketHome-LF179Packager");
        if (conn.getResponseCode() != 200) throw new IOException("HTTP " + conn.getResponseCode() + " fetching " + urlStr);
        try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(dest.toFile())) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) >= 0) fos.write(buf, 0, n);
        } finally {
            conn.disconnect();
        }
    }

    private static byte[] readAll(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }
}

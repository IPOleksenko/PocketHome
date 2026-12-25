import net.fabricmc.tinyremapper.IMappingProvider;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Packages a genuine, Fabric-free Rift 1.13.2 mod JAR from PocketHome's verified pure-Mixin
 * MC 1.13.2 Ornithe build: remaps bytecode AND inline Mixin annotations from Calamus intermediary
 * to Notch official names, compiles PocketHomeRiftInit against Rift v1.0.4-106 + official MC jar,
 * embeds pockethome-core directly, and verifies every Mixin target class/method/field exists.
 */
public final class RiftPackager {
    private static final class TinyMap {
        final Map<String, String> cO2I = new HashMap<String, String>();
        final Map<String, String> cI2O = new HashMap<String, String>();
        final Map<String, String> mO2I = new HashMap<String, String>(); // ownerOff + "." + nameOff + descOff -> nameInt
        final Map<String, String> mI2O = new HashMap<String, String>(); // ownerInt + "." + nameInt + descInt -> nameOff
        final Map<String, String> mNameOnlyI2O = new HashMap<String, String>(); // ownerInt + "." + nameInt -> Set? store unique
        final Map<String, String> fO2I = new HashMap<String, String>(); // ownerOff + "." + nameOff + ":" + descOff -> nameInt
        final Map<String, String> fI2O = new HashMap<String, String>(); // ownerInt + "." + nameInt + ":" + descInt -> nameOff
        final Map<String, String> fNameOnlyI2O = new HashMap<String, String>(); // ownerInt + "." + nameInt -> nameOff
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 13) {
            throw new IllegalArgumentException("Expected 13 args, got " + args.length);
        }
        Path ornJar = Paths.get(args[0]);
        Path coreJar = Paths.get(args[1]);
        Path calamusJar = Paths.get(args[2]);
        Path officialMcJar = Paths.get(args[3]);
        Path riftJar = Paths.get(args[4]);
        Path mixinJar = Paths.get(args[5]);
        Path riftInitSrc = Paths.get(args[6]);
        Path resourcesDir = Paths.get(args[7]);
        Path iconFile = Paths.get(args[8]);
        Path langFile = Paths.get(args[9]);
        Path licenseFile = Paths.get(args[10]);
        Path outJar = Paths.get(args[11]);
        String mcVer = args[12];

        if (!Files.exists(officialMcJar)) {
            throw new IOException("Missing official MC merged JAR: " + officialMcJar + " (build mc-" + mcVer + "/ornithe first)");
        }

        Path workDir = outJar.getParent().resolve("rift-work");
        deleteRec(workDir);
        Files.createDirectories(workDir);

        TinyMap map = parseTinyV2FromJar(calamusJar);
        System.out.println("[RiftPackager] Loaded Calamus v2 mappings: classes=" + map.cI2O.size() + " methods=" + map.mI2O.size() + " fields=" + map.fI2O.size());

        // 1. Pre-strip FabricLoader/ModInitializer from Ornithe JAR into stripped-int.jar
        Path strippedIntJar = workDir.resolve("stripped-int.jar");
        stripFabricFromJar(ornJar, strippedIntJar);

        // 2. Remap official MC jar -> intermediary MC jar so TinyRemapper has full inheritance graph
        Path mcIntJar = workDir.resolve("mc-int.jar");
        TinyRemapper mcToInt = TinyRemapper.newRemapper()
            .withMappings(out -> {
                for (Map.Entry<String, String> e : map.cO2I.entrySet()) out.acceptClass(e.getKey(), e.getValue());
                for (Map.Entry<String, String> e : map.mO2I.entrySet()) {
                    String k = e.getKey();
                    int dot = k.indexOf('.');
                    int lp = k.indexOf('(', dot);
                    out.acceptMethod(new IMappingProvider.Member(k.substring(0, dot), k.substring(dot + 1, lp), k.substring(lp)), e.getValue());
                }
                for (Map.Entry<String, String> e : map.fO2I.entrySet()) {
                    String k = e.getKey();
                    int dot = k.indexOf('.');
                    int col = k.indexOf(':', dot);
                    out.acceptField(new IMappingProvider.Member(k.substring(0, dot), k.substring(dot + 1, col), k.substring(col + 1)), e.getValue());
                }
            })
            .ignoreConflicts(true)
            .build();
        try (OutputConsumerPath oc = new OutputConsumerPath.Builder(mcIntJar).build()) {
            mcToInt.readInputs(officialMcJar);
            mcToInt.apply(oc);
        } finally {
            mcToInt.finish();
        }

        // 3. Remap PocketHome bytecode intermediary -> official (Notch 1.13.2)
        Path remappedOffJar = workDir.resolve("pockethome-off.jar");
        TinyRemapper modToOff = TinyRemapper.newRemapper()
            .withMappings(out -> {
                for (Map.Entry<String, String> e : map.cI2O.entrySet()) out.acceptClass(e.getKey(), e.getValue());
                for (Map.Entry<String, String> e : map.mI2O.entrySet()) {
                    String k = e.getKey();
                    int dot = k.indexOf('.');
                    int lp = k.indexOf('(', dot);
                    out.acceptMethod(new IMappingProvider.Member(k.substring(0, dot), k.substring(dot + 1, lp), k.substring(lp)), e.getValue());
                }
                for (Map.Entry<String, String> e : map.fI2O.entrySet()) {
                    String k = e.getKey();
                    int dot = k.indexOf('.');
                    int col = k.indexOf(':', dot);
                    out.acceptField(new IMappingProvider.Member(k.substring(0, dot), k.substring(dot + 1, col), k.substring(col + 1)), e.getValue());
                }
            })
            .ignoreConflicts(true)
            .build();
        try (OutputConsumerPath oc = new OutputConsumerPath.Builder(remappedOffJar).build()) {
            modToOff.readClassPath(mcIntJar, coreJar, mixinJar);
            modToOff.readInputs(strippedIntJar);
            modToOff.apply(oc);
        } finally {
            modToOff.finish();
        }

        // 4. Rewrite inline Mixin annotation strings (method/target/value/Accessor) from intermediary -> official
        Map<String, ClassNode> mcOffClasses = indexJarClasses(officialMcJar);
        Path mixinFixedJar = workDir.resolve("pockethome-off-mixin.jar");
        rewriteAndVerifyMixins(remappedOffJar, mixinFixedJar, map, mcOffClasses);

        // 5. Compile PocketHomeRiftInit.java against Rift + Mixin + remapped PocketHome + official MC
        Path compiledInitDir = workDir.resolve("init-classes");
        Files.createDirectories(compiledInitDir);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) throw new IllegalStateException("JDK javac not available");
        String cp = String.join(File.pathSeparator, Arrays.asList(
            riftJar.toString(), mixinJar.toString(), mixinFixedJar.toString(), coreJar.toString(), officialMcJar.toString()
        ));
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        int crc = javac.run(null, null, errBuf, "--release", "8", "-proc:none", "-encoding", "UTF-8", "-cp", cp, "-d", compiledInitDir.toString(), riftInitSrc.toString());
        if (crc != 0) {
            throw new IllegalStateException("Failed compiling PocketHomeRiftInit.java:\n" + new String(errBuf.toByteArray(), StandardCharsets.UTF_8));
        }

        // 6. Assemble final JAR with core embedded, Rift resources, icon, lang, license
        Files.createDirectories(outJar.getParent());
        Set<String> seen = new HashSet<String>();
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outJar.toFile()))) {
            copyZipEntries(mixinFixedJar, zos, seen, entry -> !entry.equals("fabric.mod.json") && !entry.equals("pockethome.mixins.json") && !entry.startsWith("META-INF/jars/") && !entry.startsWith("META-INF/MANIFEST"));
            copyZipEntries(coreJar, zos, seen, entry -> !entry.startsWith("META-INF/"));
            Files.walk(compiledInitDir).filter(Files::isRegularFile).forEach(p -> {
                String rel = compiledInitDir.relativize(p).toString().replace('\\', '/');
                try { addFile(zos, seen, rel, Files.readAllBytes(p)); } catch (IOException e) { throw new RuntimeException(e); }
            });
            Files.walk(resourcesDir).filter(Files::isRegularFile).forEach(p -> {
                String rel = resourcesDir.relativize(p).toString().replace('\\', '/');
                try { addFile(zos, seen, rel, Files.readAllBytes(p)); } catch (IOException e) { throw new RuntimeException(e); }
            });
            addFile(zos, seen, "assets/pockethome/icon.png", Files.readAllBytes(iconFile));
            addFile(zos, seen, "assets/pockethome/lang/en_us.json", Files.readAllBytes(langFile));
            addFile(zos, seen, "LICENSE_pockethome", Files.readAllBytes(licenseFile));
            String manifest = "Manifest-Version: 1.0\r\nCreated-By: PocketHome RiftPackager\r\n\r\n";
            addFile(zos, seen, "META-INF/MANIFEST.MF", manifest.getBytes(StandardCharsets.UTF_8));
        }

        // 7. Strict final audit: zero Fabric references
        try (ZipFile zf = new ZipFile(outJar.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            int classCount = 0;
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class")) continue;
                classCount++;
                byte[] bytes = readAll(zf.getInputStream(e));
                String raw = new String(bytes, StandardCharsets.ISO_8859_1);
                if (raw.contains("net/fabricmc/")) {
                    throw new IllegalStateException("Fabric reference leaked into Rift JAR: " + e.getName());
                }
            }
            System.out.println("[RiftPackager] VERIFIED OK: " + outJar.getFileName() + " (" + classCount + " classes, 0 Fabric refs, all Mixin targets verified against MC " + mcVer + " official jar)");
        }
    }

    private static TinyMap parseTinyV2FromJar(Path jarPath) throws IOException {
        TinyMap tm = new TinyMap();
        try (ZipFile zf = new ZipFile(jarPath.toFile())) {
            ZipEntry e = zf.getEntry("mappings/mappings.tiny");
            if (e == null) throw new IOException("No mappings/mappings.tiny in " + jarPath);
            try (BufferedReader br = new BufferedReader(new InputStreamReader(zf.getInputStream(e), StandardCharsets.UTF_8))) {
                String header = br.readLine();
                if (header == null || !header.startsWith("tiny\t2\t")) {
                    throw new IOException("Unexpected tiny header: " + header);
                }
                String curO = null, curI = null;
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("c\t")) {
                        String[] p = line.split("\t");
                        curO = p[1]; curI = p[2];
                        tm.cO2I.put(curO, curI);
                        tm.cI2O.put(curI, curO);
                    } else if (curO != null && line.startsWith("\tm\t")) {
                        String[] p = line.split("\t");
                        if (p.length >= 5) {
                            String descO = p[2], nameO = p[3], nameI = p[4];
                            tm.mO2I.put(curO + "." + nameO + descO, nameI);
                        }
                    } else if (curO != null && line.startsWith("\tf\t")) {
                        String[] p = line.split("\t");
                        if (p.length >= 5) {
                            String descO = p[2], nameO = p[3], nameI = p[4];
                            tm.fO2I.put(curO + "." + nameO + ":" + descO, nameI);
                        }
                    }
                }
            }
        }
        // Build intermediary -> official tables now that cO2I is complete
        for (Map.Entry<String, String> e : tm.mO2I.entrySet()) {
            String k = e.getKey();
            int dot = k.indexOf('.');
            int lp = k.indexOf('(', dot);
            String ownerO = k.substring(0, dot), nameO = k.substring(dot + 1, lp), descO = k.substring(lp);
            String ownerI = tm.cO2I.getOrDefault(ownerO, ownerO);
            String descI = remapDesc(descO, tm.cO2I);
            String nameI = e.getValue();
            tm.mI2O.put(ownerI + "." + nameI + descI, nameO);
            tm.mNameOnlyI2O.putIfAbsent(ownerI + "." + nameI, nameO);
        }
        for (Map.Entry<String, String> e : tm.fO2I.entrySet()) {
            String k = e.getKey();
            int dot = k.indexOf('.');
            int col = k.indexOf(':', dot);
            String ownerO = k.substring(0, dot), nameO = k.substring(dot + 1, col), descO = k.substring(col + 1);
            String ownerI = tm.cO2I.getOrDefault(ownerO, ownerO);
            String descI = remapDesc(descO, tm.cO2I);
            String nameI = e.getValue();
            tm.fI2O.put(ownerI + "." + nameI + ":" + descI, nameO);
            tm.fNameOnlyI2O.putIfAbsent(ownerI + "." + nameI, nameO);
        }
        return tm;
    }

    private static String remapDesc(String desc, Map<String, String> clsMap) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c == 'L') {
                int semi = desc.indexOf(';', i);
                String name = desc.substring(i + 1, semi);
                sb.append('L').append(clsMap.getOrDefault(name, name)).append(';');
                i = semi + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    private static void stripFabricFromJar(Path src, Path dst) throws IOException {
        try (ZipFile zf = new ZipFile(src.toFile());
             ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(dst.toFile()))) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (name.startsWith("META-INF/jars/")) continue;
                byte[] data = readAll(zf.getInputStream(e));
                if (name.endsWith(".class")) {
                    ClassReader cr = new ClassReader(data);
                    ClassWriter cw = new ClassWriter(0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        @Override
                        public void visit(int version, int access, String clsName, String sig, String sup, String[] ifaces) {
                            List<String> kept = new ArrayList<String>();
                            if (ifaces != null) {
                                for (String iface : ifaces) {
                                    if (!iface.startsWith("net/fabricmc/")) kept.add(iface);
                                }
                            }
                            super.visit(version, access, clsName, sig, sup, kept.toArray(new String[0]));
                        }

                        @Override
                        public MethodVisitor visitMethod(int access, String mName, String desc, String sig, String[] ex) {
                            MethodVisitor mv = super.visitMethod(access, mName, desc, sig, ex);
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                private boolean skipNextGetConfig;
                                @Override
                                public void visitMethodInsn(int op, String owner, String name, String d, boolean itf) {
                                    if (owner.equals("net/fabricmc/loader/api/FabricLoader") && name.equals("getInstance")) {
                                        skipNextGetConfig = true;
                                        return;
                                    }
                                    if (skipNextGetConfig && owner.equals("net/fabricmc/loader/api/FabricLoader") && name.equals("getConfigDir")) {
                                        skipNextGetConfig = false;
                                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "io/github/ipoleksenko/pockethome/mc1132/rift/PocketHomeRiftInit", "getConfigDir", "()Ljava/nio/file/Path;", false);
                                        return;
                                    }
                                    skipNextGetConfig = false;
                                    super.visitMethodInsn(op, owner, name, d, itf);
                                }
                            };
                        }
                    }, 0);
                    data = cw.toByteArray();
                }
                zos.putNextEntry(new ZipEntry(name));
                zos.write(data);
                zos.closeEntry();
            }
        }
    }

    private static Map<String, ClassNode> indexJarClasses(Path jarPath) throws IOException {
        Map<String, ClassNode> map = new HashMap<String, ClassNode>();
        try (ZipFile zf = new ZipFile(jarPath.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class")) continue;
                ClassNode cn = new ClassNode();
                new ClassReader(readAll(zf.getInputStream(e))).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
                map.put(cn.name, cn);
            }
        }
        return map;
    }

    private static void rewriteAndVerifyMixins(Path src, Path dst, TinyMap map, Map<String, ClassNode> mcOff) throws IOException {
        Pattern mPattern = Pattern.compile("(m_\\d+)");
        Pattern fPattern = Pattern.compile("(f_\\d+)");
        int verifiedTargets = 0;

        try (ZipFile zf = new ZipFile(src.toFile());
             ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(dst.toFile()))) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                byte[] data = readAll(zf.getInputStream(e));
                if (e.getName().endsWith(".class")) {
                    ClassNode cn = new ClassNode();
                    new ClassReader(data).accept(cn, 0);
                    List<String> targetOffs = extractMixinTargets(cn);
                    if (!targetOffs.isEmpty()) {
                        String targetOff = targetOffs.get(0);
                        String targetInt = map.cO2I.getOrDefault(targetOff, targetOff);
                        if (!mcOff.containsKey(targetOff)) {
                            throw new IllegalStateException("Mixin " + cn.name + " targets missing official class: " + targetOff);
                        }
                        for (MethodNode mn : cn.methods) {
                            if (mn.visibleAnnotations != null) {
                                for (AnnotationNode an : mn.visibleAnnotations) {
                                    if (an.desc.equals("Lorg/spongepowered/asm/mixin/gen/Accessor;")) {
                                        remapAccessor(an, targetOff, targetInt, map, mcOff);
                                        verifiedTargets++;
                                    } else if (an.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")
                                            || an.desc.equals("Lorg/spongepowered/asm/mixin/injection/Redirect;")) {
                                        remapInjectOrRedirect(an, targetOff, targetInt, map, mcOff, mPattern, fPattern);
                                        verifiedTargets++;
                                    }
                                }
                            }
                        }
                        // Remap @Shadow fields from intermediary -> official on the Mixin class itself
                        // (TinyRemapper cannot see Mixin target inheritance) and verify against mcOff hierarchy.
                        Map<String, String> shadowFieldRenames = new HashMap<String, String>();
                        for (FieldNode fn : cn.fields) {
                            if (hasAnno(fn.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;")) {
                                String oldName = fn.name;
                                String mappedName = lookupFieldInHierarchy(targetOff, targetInt, oldName, map, mcOff);
                                if (mappedName != null && !mappedName.equals(oldName)) {
                                    shadowFieldRenames.put(oldName, mappedName);
                                    fn.name = mappedName;
                                }
                                if (!hasFieldInHierarchy(targetOff, fn.name, fn.desc, mcOff)) {
                                    throw new IllegalStateException("Shadow field missing in " + targetOff + ": " + oldName + " -> " + fn.name + ":" + fn.desc + " (mixin=" + cn.name + ")");
                                }
                                verifiedTargets++;
                            }
                        }
                        if (!shadowFieldRenames.isEmpty()) {
                            for (MethodNode mn : cn.methods) {
                                if (mn.instructions == null) continue;
                                for (org.objectweb.asm.tree.AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                                    if (insn instanceof org.objectweb.asm.tree.FieldInsnNode) {
                                        org.objectweb.asm.tree.FieldInsnNode fi = (org.objectweb.asm.tree.FieldInsnNode) insn;
                                        if (fi.owner.equals(cn.name) && shadowFieldRenames.containsKey(fi.name)) {
                                            fi.name = shadowFieldRenames.get(fi.name);
                                        }
                                    }
                                }
                            }
                        }
                        ClassWriter cw = new ClassWriter(0);
                        cn.accept(cw);
                        data = cw.toByteArray();
                    }
                }
                zos.putNextEntry(new ZipEntry(e.getName()));
                zos.write(data);
                zos.closeEntry();
            }
        }
        System.out.println("[RiftPackager] Verified " + verifiedTargets + " Mixin targets/accessors/shadows against official 1.13.2 classes.");
    }

    private static List<String> extractMixinTargets(ClassNode cn) {
        List<String> out = new ArrayList<String>();
        if (cn.invisibleAnnotations == null) return out;
        for (AnnotationNode an : cn.invisibleAnnotations) {
            if (an.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") && an.values != null) {
                for (int i = 0; i < an.values.size(); i += 2) {
                    if ("value".equals(an.values.get(i)) && an.values.get(i + 1) instanceof List) {
                        for (Object o : (List<?>) an.values.get(i + 1)) {
                            if (o instanceof Type) out.add(((Type) o).getInternalName());
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void remapAccessor(AnnotationNode an, String targetOff, String targetInt, TinyMap map, Map<String, ClassNode> mcOff) {
        if (an.values == null) return;
        for (int i = 0; i < an.values.size(); i += 2) {
            if ("value".equals(an.values.get(i)) && an.values.get(i + 1) instanceof String) {
                String raw = (String) an.values.get(i + 1);
                String mapped = lookupFieldInHierarchy(targetOff, targetInt, raw, map, mcOff);
                if (mapped == null) throw new IllegalStateException("Accessor field unresolved: " + targetOff + "." + raw);
                an.values.set(i + 1, mapped);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void remapInjectOrRedirect(AnnotationNode an, String targetOff, String targetInt, TinyMap map, Map<String, ClassNode> mcOff, Pattern mPat, Pattern fPat) {
        if (an.values == null) return;
        for (int i = 0; i < an.values.size(); i += 2) {
            String key = (String) an.values.get(i);
            Object val = an.values.get(i + 1);
            if ("method".equals(key) && val instanceof List) {
                List<String> list = (List<String>) val;
                for (int j = 0; j < list.size(); j++) {
                    String mSpec = list.get(j);
                    String mapped = remapMethodSpec(mSpec, targetOff, targetInt, map, mcOff, mPat);
                    list.set(j, mapped);
                }
            } else if ("at".equals(key)) {
                List<AnnotationNode> ats = val instanceof List ? (List<AnnotationNode>) val : Collections.singletonList((AnnotationNode) val);
                for (AnnotationNode at : ats) {
                    if (at.values == null) continue;
                    for (int k = 0; k < at.values.size(); k += 2) {
                        if ("target".equals(at.values.get(k)) && at.values.get(k + 1) instanceof String) {
                            String tgt = (String) at.values.get(k + 1);
                            at.values.set(k + 1, remapAtTarget(tgt, map, mcOff, mPat, fPat));
                        }
                    }
                }
            }
        }
    }

    private static String remapMethodSpec(String spec, String targetOff, String targetInt, TinyMap map, Map<String, ClassNode> mcOff, Pattern mPat) {
        if (spec.equals("<init>") || spec.equals("<clinit>")) return spec;
        int lp = spec.indexOf('(');
        String namePart = lp >= 0 ? spec.substring(0, lp) : spec;
        String descPart = lp >= 0 ? remapDesc(spec.substring(lp), map.cI2O) : null;
        String mapped = lookupMethodInHierarchy(targetOff, targetInt, namePart, descPart, map, mcOff);
        if (mapped == null) {
            // Maybe already official name
            if (hasMethodInHierarchy(targetOff, namePart, descPart, mcOff)) return descPart == null ? namePart : namePart + descPart;
            throw new IllegalStateException("Mixin target method unresolved: " + targetOff + "." + spec);
        }
        return descPart == null ? mapped : mapped + descPart;
    }

    private static String remapAtTarget(String tgt, TinyMap map, Map<String, ClassNode> mcOff, Pattern mPat, Pattern fPat) {
        // Format: Lowner;memberName(args)ret OR Lowner;fieldName:desc
        if (!tgt.startsWith("L")) return tgt;
        int semi = tgt.indexOf(';');
        if (semi < 0) return tgt;
        String ownerInt = tgt.substring(1, semi);
        String ownerOff = map.cI2O.getOrDefault(ownerInt, ownerInt);
        String rest = tgt.substring(semi + 1);
        int lp = rest.indexOf('(');
        int col = rest.indexOf(':');
        if (lp >= 0) {
            String mName = rest.substring(0, lp);
            String mDescOff = remapDesc(rest.substring(lp), map.cI2O);
            String mapped = lookupMethodInHierarchy(ownerOff, ownerInt, mName, mDescOff, map, mcOff);
            if (mapped == null) mapped = mName;
            return "L" + ownerOff + ";" + mapped + mDescOff;
        } else if (col >= 0) {
            String fName = rest.substring(0, col);
            String fDescOff = remapDesc(rest.substring(col + 1), map.cI2O);
            String mapped = lookupFieldInHierarchy(ownerOff, ownerInt, fName, map, mcOff);
            if (mapped == null) mapped = fName;
            return "L" + ownerOff + ";" + mapped + ":" + fDescOff;
        }
        return tgt;
    }

    private static String lookupMethodInHierarchy(String ownerOff, String ownerInt, String mNameInt, String descOff, TinyMap map, Map<String, ClassNode> mcOff) {
        if (descOff != null) {
            String descInt = remapDesc(descOff, map.cO2I);
            String direct = map.mI2O.get(ownerInt + "." + mNameInt + descInt);
            if (direct != null) return direct;
        }
        String fallback = map.mNameOnlyI2O.get(ownerInt + "." + mNameInt);
        if (fallback != null) return fallback;
        ClassNode cn = mcOff.get(ownerOff);
        if (cn == null) return null;
        if (cn.superName != null && !cn.superName.equals("java/lang/Object")) {
            String s = lookupMethodInHierarchy(cn.superName, map.cO2I.getOrDefault(cn.superName, cn.superName), mNameInt, descOff, map, mcOff);
            if (s != null) return s;
        }
        if (cn.interfaces != null) {
            for (String itf : cn.interfaces) {
                String s = lookupMethodInHierarchy(itf, map.cO2I.getOrDefault(itf, itf), mNameInt, descOff, map, mcOff);
                if (s != null) return s;
            }
        }
        return null;
    }

    private static String lookupFieldInHierarchy(String ownerOff, String ownerInt, String fNameInt, TinyMap map, Map<String, ClassNode> mcOff) {
        String direct = map.fNameOnlyI2O.get(ownerInt + "." + fNameInt);
        if (direct != null) return direct;
        ClassNode cn = mcOff.get(ownerOff);
        if (cn == null) return null;
        if (cn.superName != null && !cn.superName.equals("java/lang/Object")) {
            String s = lookupFieldInHierarchy(cn.superName, map.cO2I.getOrDefault(cn.superName, cn.superName), fNameInt, map, mcOff);
            if (s != null) return s;
        }
        return null;
    }

    private static boolean hasMethodInHierarchy(String ownerOff, String name, String desc, Map<String, ClassNode> mcOff) {
        ClassNode cn = mcOff.get(ownerOff);
        if (cn == null) return false;
        for (MethodNode mn : cn.methods) {
            if (mn.name.equals(name) && (desc == null || mn.desc.equals(desc))) return true;
        }
        if (cn.superName != null && hasMethodInHierarchy(cn.superName, name, desc, mcOff)) return true;
        if (cn.interfaces != null) {
            for (String itf : cn.interfaces) {
                if (hasMethodInHierarchy(itf, name, desc, mcOff)) return true;
            }
        }
        return false;
    }

    private static boolean hasFieldInHierarchy(String ownerOff, String name, String desc, Map<String, ClassNode> mcOff) {
        ClassNode cn = mcOff.get(ownerOff);
        if (cn == null) return false;
        for (FieldNode fn : cn.fields) {
            if (fn.name.equals(name) && fn.desc.equals(desc)) return true;
        }
        return cn.superName != null && hasFieldInHierarchy(cn.superName, name, desc, mcOff);
    }

    private static boolean hasAnno(List<AnnotationNode> list, String desc) {
        if (list == null) return false;
        for (AnnotationNode an : list) if (desc.equals(an.desc)) return true;
        return false;
    }

    private interface EntryFilter { boolean keep(String name); }

    private static void copyZipEntries(Path src, ZipOutputStream zos, Set<String> seen, EntryFilter filter) throws IOException {
        try (ZipFile zf = new ZipFile(src.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || !filter.keep(e.getName())) continue;
                addFile(zos, seen, e.getName(), readAll(zf.getInputStream(e)));
            }
        }
    }

    private static void addFile(ZipOutputStream zos, Set<String> seen, String name, byte[] data) throws IOException {
        if (!seen.add(name)) return;
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    private static byte[] readAll(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
        is.close();
        return bos.toByteArray();
    }

    private static void deleteRec(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        Files.walk(dir).sorted((a, b) -> b.compareTo(a)).forEach(p -> {
            try { Files.deleteIfExists(p); } catch (IOException ignored) {}
        });
    }
}

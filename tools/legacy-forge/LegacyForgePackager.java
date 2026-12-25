import net.fabricmc.tinyremapper.IMappingProvider;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Builds genuine, standalone Forge JARs directly from official Mojang client JARs,
 * official Forge universal/client + src zips (joined.srg/client.srg/classes.csv + fields.csv + methods.csv + packages.csv),
 * and (for pre-FML 1.1-1.2.4) compile-only Risugami's ModLoader archives.
 *
 * Output namespaces match real Forge runtime loaders:
 * - MC 1.1-1.5.1: Notch obfuscated names (OBF)
 * - MC 1.6.1-1.6.2: Searge names (SRG, with packages.csv applied)
 */
public final class LegacyForgePackager {
    private static final class FieldEntry {
        final String owner, name, desc, mapped;
        FieldEntry(String owner, String name, String desc, String mapped) {
            this.owner = owner; this.name = name; this.desc = desc; this.mapped = mapped;
        }
    }

    private static final class MethodEntry {
        final String owner, name, desc, mapped;
        MethodEntry(String owner, String name, String desc, String mapped) {
            this.owner = owner; this.name = name; this.desc = desc; this.mapped = mapped;
        }
    }

    private static final class ClassMeta {
        final String superName;
        final String[] interfaces;
        final Map<String, String> fields = new HashMap<>(); // name -> desc
        final Set<String> methods = new HashSet<>(); // name + desc
        ClassMeta(String superName, String[] interfaces) {
            this.superName = superName;
            this.interfaces = interfaces == null ? new String[0] : interfaces;
        }
    }

    private static final class Mappings {
        final Map<String, String> obfToSrgClass = new HashMap<>();
        final Map<String, String> srgToObfClass = new HashMap<>();
        final Map<String, String> srgPkgMap = new HashMap<>(); // simpleName -> pkg (for 1.6)
        final Map<String, String> seargeToMcpField = new HashMap<>();
        final Map<String, String> seargeToMcpMethod = new HashMap<>();
        final List<FieldEntry> obfToSrgFields = new ArrayList<>();
        final List<MethodEntry> obfToSrgMethods = new ArrayList<>();
        final List<FieldEntry> obfToMcpFields = new ArrayList<>();
        final List<MethodEntry> obfToMcpMethods = new ArrayList<>();
        final List<FieldEntry> mcpToTargetFields = new ArrayList<>();
        final List<MethodEntry> mcpToTargetMethods = new ArrayList<>();
        final Map<String, String> mcpToTargetClass = new HashMap<>();
        final Map<String, String> obfToMcpClass = new HashMap<>();
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 10) {
            throw new IllegalArgumentException("Expected 10 args, got " + args.length);
        }
        String mcVer = args[0];
        String fgVer = args[1];
        String mode = args[2]; // "1.2", "1.5", "1.6"
        Path cacheRoot = Paths.get(args[3]).resolve(mcVer);
        Path coreJar = Paths.get(args[4]);
        String[] srcRoots = args[5].split(Pattern.quote(File.pathSeparator));
        Path iconFile = Paths.get(args[6]);
        Path langFile = Paths.get(args[7]);
        Path licenseFile = Paths.get(args[8]);
        Path outJar = Paths.get(args[9]);

        boolean useSrgPackages = "1.6".equals(mode);
        boolean targetIsSrg = "1.6".equals(mode);
        boolean needsModLoader = "1.2".equals(mode);

        Files.createDirectories(cacheRoot);
        Path workDir = outJar.getParent().resolve("legacy-forge-work-" + mcVer);
        deleteRec(workDir);
        Files.createDirectories(workDir);

        System.out.println("[LegacyForgePackager] MC=" + mcVer + " Forge=" + fgVer + " mode=" + mode + " target=" + (targetIsSrg ? "SRG" : "OBF"));

        // 1. Download Mojang version JSON, client.jar, and libraries
        String manifestJson = downloadText("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", cacheRoot.resolve("version_manifest_v2.json"), false);
        String verUrl = findVersionUrl(manifestJson, mcVer);
        if (verUrl == null) throw new IOException("Minecraft version not found in Mojang manifest: " + mcVer);
        String verJson = downloadText(verUrl, cacheRoot.resolve(mcVer + ".json"), true);

        String clientUrl = findJsonField(verJson, "\"client\"\\s*:\\s*\\{[^}]*\"url\"\\s*:\\s*\"([^\"]+)\"");
        if (clientUrl == null) throw new IOException("client.jar URL not found in Mojang metadata for " + mcVer);
        Path clientJar = cacheRoot.resolve("minecraft-client.jar");
        downloadFile(clientUrl, clientJar);

        List<Path> mcLibs = downloadMojangLibraries(verJson, cacheRoot.resolve("libs"));

        // 2. Download Forge universal/client archive + src archive
        Path forgeSrcZip = cacheRoot.resolve("forge-" + fgVer + "-src.zip");
        downloadFile("https://maven.minecraftforge.net/net/minecraftforge/forge/" + fgVer + "/forge-" + fgVer + "-src.zip", forgeSrcZip);

        Path forgeBinZip = downloadFirstExisting(Arrays.asList(
            "https://maven.minecraftforge.net/net/minecraftforge/forge/" + fgVer + "/forge-" + fgVer + "-universal.jar",
            "https://maven.minecraftforge.net/net/minecraftforge/forge/" + fgVer + "/forge-" + fgVer + "-universal.zip",
            "https://maven.minecraftforge.net/net/minecraftforge/forge/" + fgVer + "/forge-" + fgVer + "-client.zip"
        ), cacheRoot.resolve("forge-" + fgVer + "-bin.zip"));

        List<Path> overlayJars = new ArrayList<>();
        overlayJars.add(forgeBinZip);

        if (needsModLoader) {
            Path modLoaderZip = cacheRoot.resolve("ModLoader-" + mcVer + ".zip");
            downloadFile("https://archive.org/download/minecraftmods_20240720/ModLoader%20" + mcVer + ".zip", modLoaderZip);
            overlayJars.add(modLoaderZip);
            System.out.println("[LegacyForgePackager] Loaded compile-only Risugami ModLoader for " + mcVer);
        }

        // 3. Build merged obfuscated MC+Forge(+ModLoader) jar
        Path obfJar = workDir.resolve("obf-mc-forge.jar");
        mergeJars(clientJar, overlayJars, obfJar);
        Map<String, ClassMeta> obfMeta = scanJar(obfJar);

        // 4. Parse mappings from Forge -src.zip
        Mappings map = parseMappingsFromForgeSrc(forgeSrcZip, obfMeta, useSrgPackages, targetIsSrg);
        System.out.println("[LegacyForgePackager] Parsed mappings: classes=" + map.obfToSrgClass.size()
            + " fields=" + map.obfToMcpFields.size() + " methods=" + map.obfToMcpMethods.size());

        // 5. Remap obf -> mcp (and obf -> srg if needed for 1.6)
        Path mcpJar = workDir.resolve("mcp-mc-forge.jar");
        remapJar(obfJar, mcpJar, mcLibs, map.obfToMcpClass, map.obfToMcpFields, map.obfToMcpMethods);

        Path targetRefJar = obfJar;
        if (targetIsSrg) {
            targetRefJar = workDir.resolve("srg-mc-forge.jar");
            remapJar(obfJar, targetRefJar, mcLibs, map.obfToSrgClass, map.obfToSrgFields, map.obfToSrgMethods);
        }

        // 6. Collect Java sources (overlay dirs override later base dirs by relative path)
        Map<String, Path> sourceByRel = new LinkedHashMap<>();
        for (int i = srcRoots.length - 1; i >= 0; i--) {
            Path root = Paths.get(srcRoots[i]);
            if (!Files.exists(root)) continue;
            Files.walk(root).filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java")).forEach(p -> {
                String rel = root.relativize(p).toString().replace('\\', '/');
                sourceByRel.put(rel, p);
            });
        }
        List<File> srcFiles = new ArrayList<>();
        for (Path p : sourceByRel.values()) srcFiles.add(p.toFile());
        if (srcFiles.isEmpty()) throw new IOException("No Java sources found in: " + args[5]);

        // 7. Compile against mcp-mc-forge.jar + coreJar + mcLibs
        Path compiledDir = workDir.resolve("compiled-mcp");
        Files.createDirectories(compiledDir);
        List<Path> compileCp = new ArrayList<>();
        compileCp.add(mcpJar);
        compileCp.add(coreJar);
        compileCp.addAll(mcLibs);
        compileJava(srcFiles, compileCp, compiledDir);

        Path compiledMcpJar = workDir.resolve("compiled-mcp.jar");
        zipDir(compiledDir, compiledMcpJar);

        // 8. Remap compiled mod JAR from MCP -> target (OBF or SRG)
        Path remappedModJar = workDir.resolve("remapped-mod.jar");
        remapJar(compiledMcpJar, remappedModJar, compileCp, map.mcpToTargetClass, map.mcpToTargetFields, map.mcpToTargetMethods);

        // 9. Package final standalone Forge JAR (mod classes + core + icon + dual en_US/en_us lang + LICENSE)
        Files.createDirectories(outJar.getParent());
        packageFinalJar(remappedModJar, coreJar, iconFile, langFile, licenseFile, outJar);

        // 10. Verify every referenced class in remappedModJar resolves in targetRefJar + libs + coreJar + JDK
        verifyCompiledJar(remappedModJar, targetRefJar, coreJar, mcLibs);
        System.out.println("[LegacyForgePackager] SUCCESS: " + outJar + " (" + Files.size(outJar) + " bytes)");
    }

    private static void parseCsvSimple(ZipFile z, String entryName, boolean skipServerOnly, Map<String, String> out) throws IOException {
        ZipEntry e = z.getEntry(entryName);
        if (e == null) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(e), StandardCharsets.UTF_8))) {
            String header = r.readLine();
            if (header == null) return;
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] cols = splitCsv(line);
                if (cols.length >= 2) {
                    if (skipServerOnly && cols.length >= 3 && "1".equals(unquote(cols[2]))) continue;
                    String srg = unquote(cols[0]);
                    String mcp = unquote(cols[1]);
                    if (!srg.isEmpty() && !mcp.isEmpty()) out.put(srg, mcp);
                }
            }
        }
    }

    private static Mappings parseMappingsFromForgeSrc(Path srcZip, Map<String, ClassMeta> obfMeta,
                                                      boolean useSrgPackages, boolean targetIsSrg) throws IOException {
        Mappings m = new Mappings();
        try (ZipFile z = new ZipFile(srcZip.toFile())) {
            ZipEntry joined = z.getEntry("forge/fml/conf/joined.srg");
            ZipEntry clientSrg = z.getEntry("forge/conf/client.srg");
            ZipEntry pkgCsv = z.getEntry("forge/fml/conf/packages.csv");
            ZipEntry classesCsv = z.getEntry("forge/conf/classes.csv");

            if (useSrgPackages && pkgCsv != null) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(pkgCsv), StandardCharsets.UTF_8))) {
                    r.readLine();
                    String line;
                    while ((line = r.readLine()) != null) {
                        String[] cols = splitCsv(line);
                        if (cols.length >= 2) {
                            m.srgPkgMap.put(unquote(cols[0]), unquote(cols[1]));
                        }
                    }
                }
            }

            if (joined != null || clientSrg != null) {
                String srgEntryName = joined != null ? "forge/fml/conf/joined.srg" : "forge/conf/client.srg";
                String fieldsEntryName = joined != null ? "forge/fml/conf/fields.csv" : "forge/conf/fields.csv";
                String methodsEntryName = joined != null ? "forge/fml/conf/methods.csv" : "forge/conf/methods.csv";
                boolean clientOnlyCsv = (joined == null && clientSrg != null);
                parseCsvSimple(z, fieldsEntryName, clientOnlyCsv, m.seargeToMcpField);
                parseCsvSimple(z, methodsEntryName, clientOnlyCsv, m.seargeToMcpMethod);

                List<String[]> rawFields = new ArrayList<>();
                List<String[]> rawMethods = new ArrayList<>();
                ZipEntry se = z.getEntry(srgEntryName);
                try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(se), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        int hash = line.indexOf('#');
                        if (hash >= 0) line = line.substring(0, hash);
                        line = line.trim();
                        if (line.startsWith("CL: ")) {
                            String[] p = line.split("\\s+");
                            if (p.length >= 3) {
                                String obf = p[1];
                                String srg = applyPkg(p[2], m.srgPkgMap, useSrgPackages);
                                m.obfToSrgClass.put(obf, srg);
                                m.srgToObfClass.put(srg, obf);
                            }
                        } else if (line.startsWith("FD: ")) {
                            String[] p = line.split("\\s+");
                            if (p.length >= 3) rawFields.add(p);
                        } else if (line.startsWith("MD: ")) {
                            String[] p = line.split("\\s+");
                            if (p.length >= 5) rawMethods.add(p);
                        }
                    }
                }

                for (Map.Entry<String, String> e : m.obfToSrgClass.entrySet()) {
                    m.obfToMcpClass.put(e.getKey(), e.getValue());
                    m.mcpToTargetClass.put(e.getValue(), targetIsSrg ? e.getValue() : e.getKey());
                }

                Set<String> usedMcpFields = new HashSet<>();
                for (String[] p : rawFields) {
                    int oi = p[1].lastIndexOf('/');
                    int si = p[2].lastIndexOf('/');
                    if (oi <= 0 || si <= 0) continue;
                    String obfCls = p[1].substring(0, oi);
                    String obfName = p[1].substring(oi + 1);
                    String srgCls = applyPkg(p[2].substring(0, si), m.srgPkgMap, useSrgPackages);
                    String srgName = p[2].substring(si + 1);
                    String mcpName = m.seargeToMcpField.getOrDefault(srgName, srgName);
                    String obfDesc = findFieldDesc(obfMeta, obfCls, obfName);
                    if (obfDesc == null) continue;
                    if (!usedMcpFields.add(srgCls + "#" + mcpName + ":" + obfDesc)) {
                        mcpName = srgName;
                    }
                    String mcpDesc = remapDesc(obfDesc, m.obfToMcpClass);
                    m.obfToSrgFields.add(new FieldEntry(obfCls, obfName, obfDesc, srgName));
                    m.obfToMcpFields.add(new FieldEntry(obfCls, obfName, obfDesc, mcpName));
                    if (!mcpName.equals(targetIsSrg ? srgName : obfName)) {
                        m.mcpToTargetFields.add(new FieldEntry(srgCls, mcpName, mcpDesc, targetIsSrg ? srgName : obfName));
                    }
                }

                Set<String> usedMcpMethods = new HashSet<>();
                for (String[] p : rawMethods) {
                    int oi = p[1].lastIndexOf('/');
                    int si = p[3].lastIndexOf('/');
                    if (oi <= 0 || si <= 0) continue;
                    String obfCls = p[1].substring(0, oi);
                    String obfName = p[1].substring(oi + 1);
                    String obfDesc = p[2];
                    String srgCls = applyPkg(p[3].substring(0, si), m.srgPkgMap, useSrgPackages);
                    String srgName = p[3].substring(si + 1);
                    String mcpName = m.seargeToMcpMethod.getOrDefault(srgName, srgName);
                    if (!usedMcpMethods.add(srgCls + "#" + mcpName + obfDesc)) {
                        mcpName = srgName;
                    }
                    String mcpDesc = remapDesc(obfDesc, m.obfToMcpClass);
                    m.obfToSrgMethods.add(new MethodEntry(obfCls, obfName, obfDesc, srgName));
                    m.obfToMcpMethods.add(new MethodEntry(obfCls, obfName, obfDesc, mcpName));
                    if (!mcpName.equals(targetIsSrg ? srgName : obfName)) {
                        m.mcpToTargetMethods.add(new MethodEntry(srgCls, mcpName, mcpDesc, targetIsSrg ? srgName : obfName));
                    }
                }
            } else if (classesCsv != null) {
                // MC 1.1 CSV-only format: classes.csv, fields.csv, methods.csv (filter strictly to side=0 client)
                try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(classesCsv), StandardCharsets.UTF_8))) {
                    r.readLine();
                    String line;
                    while ((line = r.readLine()) != null) {
                        String[] c = splitCsv(line);
                        if (c.length < 5) continue;
                        if (!"0".equals(unquote(c[4]))) continue;
                        String name = unquote(c[0]);
                        String notch = unquote(c[1]);
                        String pkg = unquote(c[3]);
                        if (notch.isEmpty() || name.isEmpty() || notch.equals("null")) continue;
                        String full = pkg.isEmpty() ? name : (pkg + "/" + name);
                        m.obfToSrgClass.put(notch, full);
                        m.srgToObfClass.put(full, notch);
                        m.obfToMcpClass.put(notch, full);
                        m.mcpToTargetClass.put(full, notch);
                    }
                }
                Set<String> usedF11 = new HashSet<>();
                ZipEntry fe = z.getEntry("forge/conf/fields.csv");
                if (fe != null) {
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(fe), StandardCharsets.UTF_8))) {
                        r.readLine();
                        String line;
                        while ((line = r.readLine()) != null) {
                            String[] c = splitCsv(line);
                            if (c.length < 9) continue;
                            if (!"0".equals(unquote(c[8]))) continue;
                            String searge = unquote(c[0]);
                            String mcpName = unquote(c[1]);
                            String obfName = unquote(c[2]);
                            String obfDesc = unquote(c[4]);
                            String clsName = unquote(c[5]);
                            String obfCls = unquote(c[6]);
                            String pkg = unquote(c[7]);
                            if (obfCls.isEmpty() || obfName.isEmpty() || obfDesc.isEmpty()) continue;
                            String full = pkg.isEmpty() ? clsName : (pkg + "/" + clsName);
                            if (!usedF11.add(full + "#" + mcpName + ":" + obfDesc)) mcpName = searge;
                            String mcpDesc = remapDesc(obfDesc, m.obfToMcpClass);
                            m.obfToMcpFields.add(new FieldEntry(obfCls, obfName, obfDesc, mcpName));
                            m.mcpToTargetFields.add(new FieldEntry(full, mcpName, mcpDesc, obfName));
                        }
                    }
                }
                Set<String> usedM11 = new HashSet<>();
                ZipEntry me = z.getEntry("forge/conf/methods.csv");
                if (me != null) {
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(me), StandardCharsets.UTF_8))) {
                        r.readLine();
                        String line;
                        while ((line = r.readLine()) != null) {
                            String[] c = splitCsv(line);
                            if (c.length < 9) continue;
                            if (!"0".equals(unquote(c[8]))) continue;
                            String searge = unquote(c[0]);
                            String mcpName = unquote(c[1]);
                            String obfName = unquote(c[2]);
                            String obfDesc = unquote(c[4]);
                            String clsName = unquote(c[5]);
                            String obfCls = unquote(c[6]);
                            String pkg = unquote(c[7]);
                            if (obfCls.isEmpty() || obfName.isEmpty() || obfDesc.isEmpty()) continue;
                            String full = pkg.isEmpty() ? clsName : (pkg + "/" + clsName);
                            if (!usedM11.add(full + "#" + mcpName + obfDesc)) mcpName = searge;
                            String mcpDesc = remapDesc(obfDesc, m.obfToMcpClass);
                            m.obfToMcpMethods.add(new MethodEntry(obfCls, obfName, obfDesc, mcpName));
                            m.mcpToTargetMethods.add(new MethodEntry(full, mcpName, mcpDesc, obfName));
                        }
                    }
                }
            } else {
                throw new IOException("No supported mapping files found inside " + srcZip);
            }
        }
        return m;
    }

    private static String applyPkg(String srgCls, Map<String, String> pkgMap, boolean enabled) {
        if (!enabled || !srgCls.startsWith("net/minecraft/src/")) return srgCls;
        String simple = srgCls.substring("net/minecraft/src/".length());
        int dollar = simple.indexOf('$');
        String lookup = dollar >= 0 ? simple.substring(0, dollar) : simple;
        String pkg = pkgMap.get(lookup);
        return (pkg != null && !pkg.isEmpty()) ? (pkg + "/" + simple) : srgCls;
    }

    private static String findFieldDesc(Map<String, ClassMeta> meta, String owner, String name) {
        ClassMeta cm = meta.get(owner);
        if (cm == null) return null;
        return cm.fields.get(name);
    }

    private static String remapDesc(String desc, Map<String, String> clsMap) {
        Type t = Type.getType(desc);
        return remapType(t, clsMap).getDescriptor();
    }

    private static Type remapType(Type t, Map<String, String> clsMap) {
        switch (t.getSort()) {
            case Type.OBJECT:
                String mapped = clsMap.get(t.getInternalName());
                return mapped != null ? Type.getObjectType(mapped) : t;
            case Type.ARRAY:
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < t.getDimensions(); i++) sb.append('[');
                sb.append(remapType(t.getElementType(), clsMap).getDescriptor());
                return Type.getType(sb.toString());
            case Type.METHOD:
                Type[] args = t.getArgumentTypes();
                Type[] newArgs = new Type[args.length];
                for (int i = 0; i < args.length; i++) newArgs[i] = remapType(args[i], clsMap);
                return Type.getMethodType(remapType(t.getReturnType(), clsMap), newArgs);
            default:
                return t;
        }
    }

    private static void remapJar(Path inputJar, Path outputJar, List<Path> classpath,
                                 Map<String, String> clsMap, List<FieldEntry> fields, List<MethodEntry> methods) throws IOException {
        TinyRemapper remapper = TinyRemapper.newRemapper()
            .ignoreConflicts(true)
            .withMappings(out -> {
                for (Map.Entry<String, String> e : clsMap.entrySet()) out.acceptClass(e.getKey(), e.getValue());
                for (FieldEntry f : fields) out.acceptField(new IMappingProvider.Member(f.owner, f.name, f.desc), f.mapped);
                for (MethodEntry m : methods) out.acceptMethod(new IMappingProvider.Member(m.owner, m.name, m.desc), m.mapped);
            })
            .build();
        try (OutputConsumerPath consumer = new OutputConsumerPath.Builder(outputJar).build()) {
            consumer.addNonClassFiles(inputJar);
            remapper.readInputs(inputJar);
            for (Path cp : classpath) {
                if (Files.exists(cp)) remapper.readClassPath(cp);
            }
            remapper.apply(consumer);
        } finally {
            remapper.finish();
        }
    }

    private static void compileJava(List<File> sources, List<Path> cp, Path outDir) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("JDK compiler unavailable");
        DiagnosticCollector<JavaFileObject> diags = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(diags, null, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(sources);
            StringBuilder cpStr = new StringBuilder();
            for (Path p : cp) {
                if (cpStr.length() > 0) cpStr.append(File.pathSeparatorChar);
                cpStr.append(p.toAbsolutePath());
            }
            List<String> opts = Arrays.asList("--release", "8", "-encoding", "UTF-8", "-cp", cpStr.toString(), "-d", outDir.toAbsolutePath().toString(), "-Xlint:-options");
            boolean ok = Boolean.TRUE.equals(compiler.getTask(null, fm, diags, opts, null, units).call());
            if (!ok) {
                StringBuilder sb = new StringBuilder("Compilation failed:\n");
                for (Diagnostic<? extends JavaFileObject> d : diags.getDiagnostics()) {
                    if (d.getKind() == Diagnostic.Kind.ERROR) {
                        sb.append("  error: ").append(d.getSource() != null ? d.getSource().getName() : "?")
                          .append(":").append(d.getLineNumber()).append(": ").append(d.getMessage(null)).append('\n');
                    }
                }
                throw new IOException(sb.toString());
            }
        }
    }

    private static void verifyCompiledJar(Path modJar, Path targetMcJar, Path coreJar, List<Path> libs) throws IOException {
        Map<String, ClassMeta> known = new HashMap<>();
        known.putAll(scanJar(targetMcJar));
        known.putAll(scanJar(coreJar));
        known.putAll(scanJar(modJar));
        for (Path l : libs) if (Files.exists(l)) known.putAll(scanJar(l));

        List<String> missingClasses = new ArrayList<>();
        try (ZipFile z = new ZipFile(modJar.toFile())) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class")) continue;
                byte[] bytes = readAll(z.getInputStream(e));
                ClassReader cr = new ClassReader(bytes);
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int op, String owner, String mname, String mdesc, boolean itf) {
                                if (owner.startsWith("net/minecraft") && !known.containsKey(owner)) {
                                    missingClasses.add(owner + "." + mname + mdesc);
                                }
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }
        if (!missingClasses.isEmpty()) {
            throw new IOException("Verification failed; missing target MC classes: " + missingClasses.subList(0, Math.min(10, missingClasses.size())));
        }
    }

    private static void mergeJars(Path baseJar, List<Path> overlays, Path outJar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        readJarEntries(baseJar, entries, true);
        for (Path ov : overlays) readJarEntries(ov, entries, true);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outJar.toFile()))) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
    }

    private static void readJarEntries(Path jar, Map<String, byte[]> out, boolean skipMetaInf) throws IOException {
        try (ZipFile z = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (skipMetaInf && name.startsWith("META-INF/")) continue;
                out.put(name, readAll(z.getInputStream(e)));
            }
        }
    }

    private static void packageFinalJar(Path modJar, Path coreJar, Path iconFile, Path langFile, Path licenseFile, Path outJar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        readJarEntries(coreJar, entries, true);
        readJarEntries(modJar, entries, false);
        entries.put("assets/pockethome/icon.png", Files.readAllBytes(iconFile));
        byte[] langBytes = Files.readAllBytes(langFile);
        entries.put("assets/pockethome/lang/en_US.lang", langBytes);
        entries.put("assets/pockethome/lang/en_us.lang", langBytes);
        if (Files.exists(licenseFile)) entries.put("LICENSE_pockethome", Files.readAllBytes(licenseFile));
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outJar.toFile()))) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
    }

    private static Map<String, ClassMeta> scanJar(Path jar) throws IOException {
        Map<String, ClassMeta> map = new HashMap<>();
        try (ZipFile z = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class")) continue;
                ClassReader cr = new ClassReader(readAll(z.getInputStream(e)));
                String name = cr.getClassName();
                ClassMeta cm = new ClassMeta(cr.getSuperName(), cr.getInterfaces());
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public FieldVisitor visitField(int acc, String fn, String fd, String sig, Object val) {
                        cm.fields.put(fn, fd); return null;
                    }
                    @Override public MethodVisitor visitMethod(int acc, String mn, String md, String sig, String[] ex) {
                        cm.methods.add(mn + md); return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                map.put(name, cm);
            }
        }
        return map;
    }

    private static List<Path> downloadMojangLibraries(String verJson, Path libsDir) throws IOException {
        Files.createDirectories(libsDir);
        List<Path> result = new ArrayList<>();
        Matcher m = Pattern.compile("\"artifact\"\\s*:\\s*\\{[^}]*\"path\"\\s*:\\s*\"([^\"]+\\.jar)\"[^}]*\"url\"\\s*:\\s*\"([^\"]+)\"").matcher(verJson);
        while (m.find()) {
            String rel = m.group(1);
            String url = m.group(2);
            if (rel.contains("natives-") || rel.contains("platform")) continue;
            Path dest = libsDir.resolve(Paths.get(rel).getFileName().toString());
            try {
                downloadFile(url, dest);
                result.add(dest);
            } catch (IOException ignored) {}
        }
        return result;
    }

    private static String findVersionUrl(String manifestJson, String mcVer) {
        String key = mcVer.equals("1.0.0") ? "1.0" : mcVer;
        Matcher m = Pattern.compile("\"id\"\\s*:\\s*\"" + Pattern.quote(key) + "\"[^}]*\"url\"\\s*:\\s*\"([^\"]+)\"").matcher(manifestJson);
        return m.find() ? m.group(1) : null;
    }

    private static String findJsonField(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static String downloadText(String url, Path cache, boolean useCache) throws IOException {
        if (useCache && Files.exists(cache) && Files.size(cache) > 0) {
            return new String(Files.readAllBytes(cache), StandardCharsets.UTF_8);
        }
        downloadFile(url, cache);
        return new String(Files.readAllBytes(cache), StandardCharsets.UTF_8);
    }

    private static Path downloadFirstExisting(List<String> urls, Path dest) throws IOException {
        if (Files.exists(dest) && Files.size(dest) > 0) return dest;
        IOException last = null;
        for (String u : urls) {
            try {
                downloadFile(u, dest);
                return dest;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("All downloads failed for " + dest);
    }

    private static void downloadFile(String urlStr, Path dest) throws IOException {
        if (Files.exists(dest) && Files.size(dest) > 0) return;
        Files.createDirectories(dest.getParent());
        String cur = urlStr;
        for (int hops = 0; hops < 8; hops++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(cur).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "PocketHome-LegacyForgePackager");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                cur = conn.getHeaderField("Location");
                conn.disconnect();
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new IOException("HTTP " + code + " fetching " + cur);
            }
            Path tmp = dest.resolveSibling(dest.getFileName() + ".part");
            try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(tmp.toFile())) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = is.read(buf)) >= 0) fos.write(buf, 0, n);
            } finally {
                conn.disconnect();
            }
            Files.move(tmp, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        throw new IOException("Too many redirects for " + urlStr);
    }

    private static void zipDir(Path dir, Path outZip) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outZip.toFile()))) {
            Files.walk(dir).filter(Files::isRegularFile).forEach(p -> {
                String entry = dir.relativize(p).toString().replace('\\', '/');
                try {
                    zos.putNextEntry(new ZipEntry(entry));
                    zos.write(Files.readAllBytes(p));
                    zos.closeEntry();
                } catch (IOException e) { throw new RuntimeException(e); }
            });
        }
    }

    private static byte[] readAll(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    private static String[] splitCsv(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQ = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQ = !inQ;
            else if (c == ',' && !inQ) { out.add(cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }

    private static String unquote(String s) {
        s = s.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) return s.substring(1, s.length() - 1);
        return s;
    }

    private static void deleteRec(Path p) throws IOException {
        if (!Files.exists(p)) return;
        Files.walk(p).sorted((a, b) -> b.compareTo(a)).forEach(x -> {
            try { Files.deleteIfExists(x); } catch (IOException ignored) {}
        });
    }
}

package art.picotronnest.executionlab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Read-only cart discovery and a session-scoped bridge to the official process API. */
final class GameLibrary implements AutoCloseable {
    static volatile GameLibrary current;
    final File home, bridge, startup;
    final String token=UUID.randomUUID().toString();
    private volatile boolean closed;
    private File frontendFile;
    private volatile String frontendRequest;
    static final String NATIVE_DIR="/appdata/picotronnest_launcher";
    final String nativeDir;
    static final class Entry {
        final String title,path,source; final File cover;
        Entry(String title,String path,String source,File cover) { this.title=title; this.path=path; this.source=source; this.cover=cover; }
    }
    static final class Scan {
        final List<Entry> entries=new ArrayList<>();
        int pico8, skippedCache;
        String explanation() {
            String text=pico8==0 ? "" : "\n"+pico8+" PICO-8 cartridges skipped. Use Picotron .p64 or .p64.png versions; renaming does not convert them.";
            if (skippedCache>0) text+="\n"+skippedCache+" cached cartridges could not be indexed. Open them in Splore, or import a separate Picotron download through Settings and projects.";
            return text;
        }
    }
    GameLibrary(File home,File session) throws IOException {
        this.home=home;
        nativeDir=mountPoint(home);
        bridge=new File(session,"game-library"); Files.createDirectory(bridge.toPath());
        // PRoot overlays these session files. The user's startup and home are never edited.
        File original=ProjectFiles.safe(home,"drive/appdata/system/startup.lua");
        // A previous guest bind may leave a zero-byte, mode-000 placeholder.
        // It contains no startup script. Preserve its permissions and contents.
        boolean empty=Files.isRegularFile(original.toPath(),LinkOption.NOFOLLOW_LINKS) && Files.size(original.toPath())==0;
        byte[] source=original.exists() && !empty ? read(original,65536) : new byte[0];
        String user=new String(source,StandardCharsets.UTF_8);
        if (user.startsWith("\ufeff")) user=user.substring(1);
        String header="";
        if (user.startsWith("--[[pod")) {
            int end=user.indexOf("]]",7);
            if (end<0) throw new IOException("startup metadata unavailable");
            header=user.substring(0,end+2)+"\n"; user=user.substring(end+2);
        }
        startup=new File(session,"library-startup.lua");
        write(startup,header+"-- PicotronNest session launcher (original startup follows unchanged).\n"
                +"pcall(function() create_process(\""+nativeDir+"/service.lua\") end)\n"+user);
        write(new File(bridge,"service.lua"),script(token,nativeDir));
        current=this;
    }
    private static String mountPoint(File home) throws IOException {
        for (int i=0;i<32;i++) {
            String name=i==0 ? NATIVE_DIR : NATIVE_DIR+"_"+i;
            File candidate=ProjectFiles.safe(home,"drive"+name);
            if (!Files.exists(candidate.toPath(),LinkOption.NOFOLLOW_LINKS)) return name;
            // PRoot can leave an empty directory at an earlier bind destination.
            String[] entries=candidate.list();
            if (entries!=null && entries.length==0) return name;
        }
        throw new IOException("No free Picotron launcher mount point.");
    }
    static String script(String token,String nativeDir) {
        return "-- Original PicotronNest helper; no runtime code is modified.\n"
            +"local root=\""+nativeDir+"/\"\nlocal seen=\"\"\nlocal tick=0\n"
            +"store(root..\"ready.txt\",\""+token+"\")\n"
            +"function _update()\n"
            +" tick=(tick+1)%6 if tick~=0 then return end\n"
            +" local request=fetch(root..\"request.txt\")\n"
            +" if type(request)~=\"string\" then return end\n"
            +" local id,path=request:match(\"^([%x%-]+)\\n([^\\n]+)\\n?$\")\n"
            +" if not id or id==seen then return end\n seen=id\n"
            +" local ok,pid=pcall(function() if fstat(path..\"/main.lua\")~=\"file\" then return end return create_process(path,{window_attribs={show_in_workspace=true}}) end)\n"
            +" store(root..\"reply.txt\",id..\"\\n\"..(ok and type(pid)==\"number\" and pid>0 and tostring(pid) or \"FAILED\"))\n"
            +"end\n";
    }
    void bindings(List<String> command,int index) {
        if (frontendFile!=null) command.addAll(index,Arrays.asList("-b",frontendFile.getPath()+":/home/drive"+nativeDir+"/"+frontendFile.getName()));
        command.addAll(index,Arrays.asList("-b",bridge.getPath()+":/home/drive"+nativeDir,
                "-b",startup.getPath()+":/home/drive/appdata/system/startup.lua"));
    }
    List<Entry> entries() throws IOException {
        return discover().entries;
    }
    Scan discover() throws IOException {
        if (closed) throw new IOException("Picotron session ended");
        Scan discovery=new Scan(); List<Entry> result=discovery.entries; int[] visited={0};
        File drive=ProjectFiles.safe(home,"drive");
        scan(drive,drive,"",0,visited,discovery);
        File cache=ProjectFiles.safe(home,"cache/carts"); File[] files=cache.listFiles();
        if (files!=null) for (File file:files) {
            if (++visited[0]>8192) throw new IOException("Library is too large to scan");
            String name=file.getName();
            if (!file.isFile() || Files.isSymbolicLink(file.toPath())
                    || !file.getCanonicalFile().equals(file.getAbsoluteFile())) continue;
            if (ProjectFiles.pico8Name(name)) { discovery.pico8++; continue; }
            // Only the observed native cache naming scheme maps to a proven BBS URI.
            if (name.matches("[a-zA-Z0-9_\\-]+\\.p64\\.png") && file.length()>8)
                result.add(new Entry(title(name),"bbs://"+name.substring(0,name.length()-4),"Downloaded",file));
            else if (!ProjectFiles.cartridgeSuffix(name).isEmpty()) discovery.skippedCache++;
        }
        result.sort(Comparator.comparing((Entry e)->e.title.toLowerCase(Locale.ROOT)).thenComparing(e->e.path));
        if (result.size()>512) throw new IOException("Library exceeds 512 cartridges");
        return discovery;
    }
    private static void scan(File root,File dir,String prefix,int depth,int[] visited,Scan out) throws IOException {
        if (depth>12) return;
        File[] children=dir.listFiles(); if (children==null) return;
        for (File file:children) {
            if (++visited[0]>8192) throw new IOException("Library is too large to scan");
            String name=prefix+file.getName();
            if (Files.isSymbolicLink(file.toPath()) || !file.getCanonicalFile().equals(file.getAbsoluteFile())) continue;
            if (name.equals("appdata") || file.getName().startsWith(".")) continue;
            try { ProjectFiles.safe(root,name); } catch (IOException unsafe) { continue; }
            if (ProjectFiles.pico8Name(name)) { out.pico8++; continue; }
            String suffix=ProjectFiles.cartridgeSuffix(name);
            if (!suffix.isEmpty() && (file.isFile() || suffix.length()==4 && file.isDirectory())) {
                out.entries.add(new Entry(title(file.getName()),"/"+name,"On Picotron Drive",suffix.length()==8 ? file : null));
            } else if (file.isDirectory()) scan(root,file,name+"/",depth+1,visited,out);
        }
    }
    private static String title(String name) { return name.substring(0,name.length()-ProjectFiles.cartridgeSuffix(name).length()).replace('_',' '); }
    synchronized void launch(Entry entry) throws IOException,InterruptedException {
        if (closed) throw new IOException("Picotron session ended");
        if (frontendRequest!=null) throw new IOException("The selected frontend cartridge is still starting.");
        if (!text(new File(bridge,"ready.txt")).contains(token))
            throw new IOException("The game launcher is not ready in this Picotron version. You can still launch games in Splore.");
        boolean found=false;
        for (Entry available:entries()) if (available.path.equals(entry.path)) { found=true; break; }
        if (!found || entry.path.contains("\n") || entry.path.contains("\r")) throw new IOException("Cartridge is no longer available");
        String id=enqueue(entry.path);
        awaitReply(id,10000);
    }
    synchronized String prepareFrontend(File file) throws IOException {
        if (frontendFile!=null || !file.getName().matches("[a-f0-9]{64}\\.p64(\\.png)?"))
            throw new IOException("Invalid staged cartridge.");
        ProjectFiles.validateCartridge(file,file.getName());
        Files.createFile(new File(bridge,file.getName()).toPath()); // PRoot bind target only
        frontendFile=file;
        frontendRequest=enqueue(nativeDir+"/"+file.getName());
        return frontendRequest;
    }
    private String enqueue(String path) throws IOException {
        String id=UUID.randomUUID().toString();
        File pending=new File(bridge,"pending.txt"); write(pending,id+"\n"+path);
        Files.move(pending.toPath(),new File(bridge,"request.txt").toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        return id;
    }
    void awaitFrontend(String id) throws IOException,InterruptedException {
        try { awaitReply(id,90000); }
        finally { frontendRequest=null; }
    }
    void awaitReply(String id,long timeoutMillis) throws IOException,InterruptedException {
        long deadline=System.nanoTime()+timeoutMillis*1_000_000L;
        while (!closed && System.nanoTime()<deadline) {
            String reply=text(new File(bridge,"reply.txt"));
            int start=reply.indexOf(id+"\n");
            if (start>=0) {
                String value=reply.substring(start+id.length()+1).trim();
                if (value.matches("[1-9][0-9]*")) return;
                throw new IOException("Picotron could not start this cartridge. Check its runtime requirements.");
            }
            Thread.sleep(50);
        }
        throw new IOException("Picotron did not confirm launch. Check its screen before trying again.");
    }
    private static String text(File file) throws IOException { return file.isFile() ? new String(read(file,4096),StandardCharsets.UTF_8) : ""; }
    private static byte[] read(File file,int maximum) throws IOException {
        if (!file.isFile() || file.length()>maximum) throw new IOException("Library file exceeds size limit");
        try (InputStream in=new FileInputStream(file); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] bytes=new byte[4096]; int n;
            while ((n=in.read(bytes))!=-1) { if (out.size()+n>maximum) throw new IOException("Library file exceeds size limit"); out.write(bytes,0,n); }
            return out.toByteArray();
        }
    }
    private static void write(File file,String text) throws IOException {
        try (FileOutputStream out=new FileOutputStream(file)) { out.write(text.getBytes(StandardCharsets.UTF_8)); out.getFD().sync(); }
    }
    @Override public void close() { closed=true; if (current==this) current=null; }
}

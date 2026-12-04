package art.picotronnest.executionlab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

final class FrontendCartChecks {
    interface Action { void run() throws Exception; }
    static void reject(Action action) throws Exception {
        try { action.run(); } catch (IOException expected) { return; }
        throw new AssertionError("unexpected success");
    }
    static void check(boolean value) { if (!value) throw new AssertionError(); }

    public static void main(String[] args) throws Exception {
        File cache=new File(args[0]); Files.createDirectories(cache.toPath());
        String stable=null;
        byte[] text="picotron cartridge // fixture\nversion 2\n\n:: main.lua\nprint(42)\n".getBytes(StandardCharsets.UTF_8);
        byte[] png={(byte)137,80,78,71,13,10,26,10}; // transport test; native validation is separate
        reject(() -> new FrontendCart(cache,"../../home"));
        for (String name:new String[]{"Луна (1).P64","Renamed.p64","Lune.P64.PnG"}) {
            FrontendCart request=FrontendCart.begin(cache);
            reject(() -> FrontendCart.begin(cache));
            byte[] source=name.endsWith("PnG") ? png : text;
            request.stage(new ByteArrayInputStream(source),name,() -> false);
            FrontendCart restored=new FrontendCart(cache,request.id);
            restored.resumePending();
            File file=restored.consume();
            check(Arrays.equals(source,Files.readAllBytes(file.toPath())));
            if (source==text) {
                if (stable!=null) check(stable.equals(file.getName()));
                stable=file.getName();
            }
            reject(restored::consume);
            reject(request::resumePending);
            File session=Files.createTempDirectory(cache.toPath(),"session-").toFile();
            try (GameLibrary library=new GameLibrary(new File(cache,"home"),session)) {
                String id=library.prepareFrontend(file);
                reject(() -> library.prepareFrontend(file));
                String path=GameLibrary.NATIVE_DIR+"/"+file.getName();
                String queued=new String(Files.readAllBytes(new File(library.bridge,"request.txt").toPath()),StandardCharsets.UTF_8);
                check(queued.equals(id+"\n"+path) && library.entries().isEmpty());
                List<String> command=new ArrayList<>(); library.bindings(command,0);
                check(command.contains(file.getPath()+":/home/drive"+path));
                Files.write(new File(library.bridge,"reply.txt").toPath(),(id+"\nFAILED").getBytes(StandardCharsets.US_ASCII));
                reject(() -> library.awaitReply(id,100));
            } finally { restored.release(); }
            check(!file.exists()); reject(restored::resumePending);
        }
        FrontendCart cancelled=FrontendCart.begin(cache);
        for (String name:new String[]{"x.p8.png","x.png","../x.p64"})
            reject(() -> cancelled.stage(new ByteArrayInputStream(text),name,() -> false));
        reject(() -> cancelled.stage(new ByteArrayInputStream(text),"x.p64.png",() -> false));
        reject(() -> cancelled.stage(new ByteArrayInputStream(text),"x.p64",() -> true));
        cancelled.release();
        FrontendCart next=FrontendCart.begin(cache);
        cancelled.release(); reject(() -> FrontendCart.begin(cache));
        next.release();
        System.out.println("PASS frontend staging, stable paths, restore, exclusive consumption, binds, rejection, cancellation and cleanup");
    }
}

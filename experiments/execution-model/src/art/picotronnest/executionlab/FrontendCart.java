package art.picotronnest.executionlab;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/** One private pending selection. A fresh selection supersedes abandoned process state.
 * Only the matching request can consume or release its directory. */
final class FrontendCart {
    private static String owner;
    private final File root;
    final String id;
    private final File directory;

    FrontendCart(File cache,String id) throws IOException {
        if (id==null || !id.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}"))
            throw new IOException("Invalid frontend request.");
        this.id=id;
        root=new File(cache,"frontend-carts");
        directory=new File(root,id);
    }

    static synchronized FrontendCart begin(File cache) throws IOException {
        if (owner!=null) throw new IOException("Another cartridge request is open. Finish it before choosing a game.");
        FrontendCart cart=new FrontendCart(cache,UUID.randomUUID().toString());
        Files.createDirectories(cart.root.toPath());
        File[] abandoned=cart.root.listFiles();
        if (abandoned==null) throw new IOException("Cartridge staging is unavailable.");
        for (File prior:abandoned) erase(prior);
        Files.createDirectory(cart.directory.toPath());
        owner=cart.id;
        return cart;
    }

    void stage(InputStream input,String displayName,RuntimeStore.Cancel cancel) throws IOException {
        String suffix=ProjectFiles.validateCartridgeName(displayName).toLowerCase(java.util.Locale.ROOT);
        // Provider names never become host or guest paths.
        File copy=ProjectFiles.stageCartridge(directory,input,"cartridge"+suffix,cancel);
        String name=RuntimeStore.digest(copy)+suffix;
        Files.move(copy.toPath(),new File(directory,name).toPath(),StandardCopyOption.ATOMIC_MOVE);
        Files.delete(copy.getParentFile().toPath());
    }

    void resumePending() throws IOException {
        synchronized (FrontendCart.class) {
            if (owner!=null && !owner.equals(id) || !directory.isDirectory() || new File(directory,"started").exists())
                throw new IOException("This cartridge request has expired. Select it again in your frontend.");
            owner=id;
        }
    }

    File consume() throws IOException {
        synchronized (FrontendCart.class) {
            resumePending();
            File[] files=directory.listFiles();
            if (files==null || files.length!=1 || !files[0].getName().matches("[a-f0-9]{64}\\.p64(\\.png)?")
                    || !Files.isRegularFile(files[0].toPath(),LinkOption.NOFOLLOW_LINKS))
                throw new IOException("The staged cartridge is unavailable. Select it again.");
            Files.createFile(new File(directory,"started").toPath());
            return files[0];
        }
    }

    void release() throws IOException {
        synchronized (FrontendCart.class) {
            try { erase(directory); }
            finally { if (id.equals(owner)) owner=null; }
        }
    }

    private static void erase(File file) throws IOException {
        if (Files.isDirectory(file.toPath(),LinkOption.NOFOLLOW_LINKS)) {
            File[] children=file.listFiles();
            if (children==null) throw new IOException("Could not clean up the cartridge copy.");
            for (File child:children) erase(child);
        }
        Files.deleteIfExists(file.toPath());
    }
}

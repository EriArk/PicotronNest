package art.picotronnest.executionlab;

import java.io.File;
import java.io.IOException;

/** Session-scoped receipt survives Activity recreation. Prepared once before spawning the guest. */
final class FrontendPlay {
    final FrontendCart request;
    final File file;
    volatile String error;
    volatile boolean confirmed;

    FrontendPlay(FrontendCart request) throws IOException {
        this.request=request;
        file=request.consume();
    }

    void prepare(GameLibrary library) throws IOException {
        String id=library.prepareFrontend(file);
        new Thread(() -> {
            try { library.awaitFrontend(id); confirmed=true; }
            catch (IOException | InterruptedException failed) { error=failed.getMessage(); }
        },"frontend-launch-receipt").start();
    }
}

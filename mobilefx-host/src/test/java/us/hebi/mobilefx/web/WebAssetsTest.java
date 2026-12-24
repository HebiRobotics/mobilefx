package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The files of the asset origin come from the classpath folder, never from outside of it, and the file extension sets
 * their type
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public class WebAssetsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void createView() {
        FxTestToolkit.runAndWait(() -> {
            // a made up view id, whose natives do nothing on the JVM
            view = new WebView(1000);
            engine = view.getEngine();
        });
    }

    @Test
    public void filesUnderTheFolder() {
        setAssets("/us/hebi/mobilefx/web/assets");
        assertEquals("<title>assets</title>", read("/index.html"));
        assertEquals("console.log('sub');", read("/sub/app.js"));
        assertArrayEquals(new byte[0], engine.readAsset("/empty.txt"), "an empty file is there");
    }

    @Test
    public void folderSlashesAreOptional() {
        setAssets("us/hebi/mobilefx/web/assets/");
        assertEquals("console.log('sub');", read("/sub/app.js"));
    }

    @Test
    public void missingFilesAndNoFolderAreNone() {
        assertNull(engine.readAsset("/index.html"), "no folder by default");
        setAssets("/us/hebi/mobilefx/web/assets");
        assertNull(engine.readAsset("/missing.html"));
        assertNull(engine.readAsset("/"), "no index of its own");
        setAssets(null);
        assertNull(engine.readAsset("/index.html"));
    }

    @Test
    public void pathsStayInTheFolder() {
        setAssets("/us/hebi/mobilefx/web/assets");
        assertNotNull(WebEngine.class.getResource("/us/hebi/mobilefx/web/outside.txt"), "there for the next ones");
        assertNull(engine.readAsset("/../outside.txt"));
        assertNull(engine.readAsset("/sub/../../outside.txt"));
        assertNull(engine.readAsset("/sub/../index.html"));
        assertNull(engine.readAsset("/./index.html"));
        assertNull(engine.readAsset("//index.html"));
        assertNull(engine.readAsset("/sub\\..\\index.html"));
        assertNull(engine.readAsset("index.html"), "a path starts with a slash");
        assertNull(engine.readAsset(null));
    }

    @Test
    public void aNewFolderServesItsOwnFiles() {
        setAssets("/us/hebi/mobilefx/web/assets");
        setAssets("/us/hebi/mobilefx/web/other");
        assertEquals("other", read("/index.html"));
        assertNull(engine.readAsset("/sub/app.js"));
        assertEquals("/us/hebi/mobilefx/web/other", FxTestToolkit.runAndWait(view::getAssetFolder));
    }

    @Test
    public void theClasspathRootIsNoFolder() {
        setAssets("/us/hebi/mobilefx/web/assets");
        assertThrows(IllegalArgumentException.class, () -> setAssets("/"));
        assertThrows(IllegalArgumentException.class, () -> setAssets(""));
        assertThrows(IllegalArgumentException.class, () -> setAssets("//"));
        assertEquals("/us/hebi/mobilefx/web/assets", FxTestToolkit.runAndWait(view::getAssetFolder));
        assertEquals("<title>assets</title>", read("/index.html"));
    }

    @Test
    public void typesFollowTheExtension() {
        assertEquals("text/html", WebEngine.getMimeType("/index.html"));
        assertEquals("text/javascript", WebEngine.getMimeType("/a/app.js"));
        assertEquals("text/javascript", WebEngine.getMimeType("/a/app.mjs"));
        assertEquals("text/css", WebEngine.getMimeType("/style.CSS"));
        assertEquals("application/json", WebEngine.getMimeType("/data.json"));
        assertEquals("image/svg+xml", WebEngine.getMimeType("/icon.svg"));
        assertEquals("image/jpeg", WebEngine.getMimeType("/photo.jpg"));
        assertEquals("font/woff2", WebEngine.getMimeType("/font.woff2"));
        assertEquals("application/wasm", WebEngine.getMimeType("/core.wasm"));
        assertEquals("video/mp4", WebEngine.getMimeType("/clip.mp4"));
        assertEquals("application/octet-stream", WebEngine.getMimeType("/archive.zip"));
        assertEquals("application/octet-stream", WebEngine.getMimeType("/v1.0/README"), "a dot in the folder only");
    }

    @Test
    public void originIsNoneOnTheDesktop() {
        assertNull(FxTestToolkit.runAndWait(view::getAssetOrigin));
    }

    private void setAssets(String folder) {
        FxTestToolkit.runAndWait(() -> view.setAssetFolder(folder));
    }

    private String read(String path) {
        byte[] bytes = engine.readAsset(path);
        assertNotNull(bytes, path);
        return new String(bytes, StandardCharsets.UTF_8).strip();
    }

    private WebView view;
    private WebEngine engine;

}

package io.github.boulea7.spatialfiles.core.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeRouterTest {

    @Test
    fun imageExtensionsRouteToBuiltInImage() {
        for (name in listOf("a.jpg", "photo.JPEG", "pic.png", "anim.webp", "anim.gif", "iphone.heic", "x.heif", "b.bmp", "a.avif")) {
            assertEquals("$name", PreviewKind.IMAGE, TypeRouter.route(name))
            assertTrue(TypeRouter.isBuiltInPreview(name))
        }
    }

    @Test
    fun pdfZipAndTextRouteToBuiltIn() {
        assertEquals(PreviewKind.PDF, TypeRouter.route("论文.pdf"))
        assertEquals(PreviewKind.ZIP, TypeRouter.route("资料.ZIP"))
        for (name in listOf("notes.txt", "README.md", "data.csv", "config.json", "page.xml", "build.gradle.kts", "Main.kt", "script.sh", "dump.log")) {
            assertEquals("$name", PreviewKind.TEXT, TypeRouter.route(name))
            assertTrue("$name built-in", TypeRouter.isBuiltInPreview(name))
        }
    }

    @Test
    fun videoAndAudioRouteToExternalPlayer() {
        for (name in listOf("movie.mp4", "film.mkv", "clip.mov", "show.avi", "web.webm", "phone.m4v")) {
            assertEquals("$name", PreviewKind.VIDEO, TypeRouter.route(name))
            assertFalse(TypeRouter.isBuiltInPreview(name))
        }
        for (name in listOf("song.mp3", "lossless.flac", "track.wav", "voice.aac", "podcast.ogg", "rec.m4a", "opus.opus")) {
            assertEquals("$name", PreviewKind.AUDIO, TypeRouter.route(name))
        }
    }

    @Test
    fun unknownAndUnsupportedTypesRouteExternal() {
        for (name in listOf("archive.rar", "old.7z", "app.apk", "image.psd", "disk.iso", "noext", "x.xyz")) {
            assertEquals("$name", PreviewKind.EXTERNAL, TypeRouter.route(name))
            assertFalse(TypeRouter.isBuiltInPreview(name))
        }
    }

    @Test
    fun mimeHintTakesPrecedenceAndCoversContentProviders() {
        // 扩展名缺失/不可靠时 MIME 判定。
        assertEquals(PreviewKind.IMAGE, TypeRouter.route("blob", mimeHint = "image/jpeg"))
        assertEquals(PreviewKind.PDF, TypeRouter.route("download", mimeHint = "application/pdf"))
        assertEquals(PreviewKind.ZIP, TypeRouter.route("archive", mimeHint = "application/zip"))
        assertEquals(PreviewKind.TEXT, TypeRouter.route("note", mimeHint = "text/plain"))
        assertEquals(PreviewKind.VIDEO, TypeRouter.route("v", mimeHint = "video/mp4"))
        assertEquals(PreviewKind.AUDIO, TypeRouter.route("a", mimeHint = "audio/mpeg"))
        // 带参数的 MIME。
        assertEquals(PreviewKind.TEXT, TypeRouter.route("x", mimeHint = "text/html; charset=utf-8"))
        // octet-stream 不覆盖扩展名判定。
        assertEquals(PreviewKind.PDF, TypeRouter.route("doc.pdf", mimeHint = "application/octet-stream"))
        // MIME 与扩展名冲突时 MIME 优先（提供方类型更可信）。
        assertEquals(PreviewKind.PDF, TypeRouter.route("misnamed.jpg", mimeHint = "application/pdf"))
        // 空 MIME 安全回退。
        assertEquals(PreviewKind.IMAGE, TypeRouter.route("a.png", mimeHint = "  "))
    }

    @Test
    fun mimeOnlyJsonAndScriptTypesAreText() {
        assertEquals(PreviewKind.TEXT, TypeRouter.route("x", mimeHint = "application/json"))
        assertEquals(PreviewKind.TEXT, TypeRouter.route("x", mimeHint = "application/javascript"))
        assertEquals(PreviewKind.TEXT, TypeRouter.route("x", mimeHint = "application/x-yaml"))
    }
}

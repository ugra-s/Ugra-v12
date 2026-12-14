package com.gif2sticker.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JourneyTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    private fun screen(name:String){
        ui.waitForIdle()
        ui.runOnIdle{
            val view=ui.activity.window.decorView
            val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            val file=File("build/reports/screens/$name.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }

    @Config(qualifiers="w360dp-h800dp-xhdpi")
    @Test fun navigationAndPacks(){
        ui.waitUntil(5000){ui.activity.studio.busy==null}
        ui.onNodeWithText("Choose from device").assertIsDisplayed()
        screen("home")
        ui.onNodeWithText("X post link").performTextInput("https://x.com/i/status/123")
        ui.onNodeWithText("Fetch post").assertIsEnabled()
        ui.onNodeWithContentDescription("Clear link").performClick()
        ui.onNodeWithText("Editor").performClick()
        ui.onNodeWithText("Import").performClick()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onAllNodesWithText("Live glass").fetchSemanticsNodes().firstOrNull()?.let{ui.onNodeWithText("Live glass").performClick()}
        ui.onNodeWithContentDescription("Close settings").performClick()
        ui.onNodeWithText("Library").performClick()
        ui.runOnIdle{ui.activity.studio.name(null,"Friends")}
        ui.waitForIdle();ui.waitUntil(5000){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();ui.activity.studio.packs.isNotEmpty() && ui.activity.studio.busy==null}
        ui.onNodeWithText("Friends").assertExists()
        screen("library")
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Light").performClick()
        screen("settings")
        ui.onNodeWithText("About Gifpeel").performScrollTo().performClick()
        ui.onNodeWithText("FFmpeg 7.1.2").assertExists()
        ui.onNodeWithContentDescription("Back to settings").performClick()
        ui.onNodeWithContentDescription("Close settings").performScrollTo().performClick()
        ui.onNodeWithText("Friends").assertExists()
    }

    @Test fun gifToPack(){
        val ffmpeg=File("/usr/bin/ffmpeg")
        Assume.assumeTrue(ffmpeg.canExecute())
        val activity=ui.activity
        val studio=activity.studio
        ui.waitUntil(5000){studio.busy==null}
        val dir=activity.cacheDir
        java.nio.file.Files.createSymbolicLink(File(dir,"libgifffmpeg.so").toPath(),ffmpeg.toPath())
        activity.application.applicationInfo.nativeLibraryDir=dir.path
        val file=File(dir,"sample.gif")
        val process=ProcessBuilder(ffmpeg.path,"-loglevel","error","-f","lavfi","-i",
            "testsrc2=s=248x144:r=12","-t","1.75",file.path).inheritIO().start()
        Assert.assertEquals(0,process.waitFor())
        ui.runOnIdle{studio.load(android.net.Uri.fromFile(file))}
        ui.waitForIdle();ui.waitUntil(8000){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();studio.busy==null}
        Assert.assertNotNull(studio.notice.toString(),studio.clip)
        ui.onNodeWithText("Crop").performClick()
        ui.onNodeWithText("Fill").performScrollTo().performClick()
        ui.onNodeWithText("Text").performScrollTo().performClick()
        ui.onNodeWithText("Caption").performScrollTo().performTextInput("Hello!")
        ui.onNodeWithText("Preview edits").performScrollTo().performClick()
        ui.waitForIdle();ui.waitUntil(12000){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();studio.busy==null}
        Assert.assertNotNull(studio.notice.toString(),studio.proof)
        ui.onNodeWithContentDescription("Rendered sticker").performScrollTo()
        screen("editor")
        ui.onNodeWithText("Save sticker").performClick()
        ui.waitForIdle();ui.waitUntil(8000){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();studio.busy==null}
        Assert.assertTrue(studio.notice.toString(),studio.packs.singleOrNull()?.stickers?.size==1)
        ui.onNodeWithText("Add 2 more for WhatsApp").assertExists()
        ui.mainClock.advanceTimeBy(3000)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        ui.onNodeWithText("Sticker saved").assertDoesNotExist()
        screen("saved")
    }
}

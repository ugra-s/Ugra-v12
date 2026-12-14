package com.gif2sticker.app

import android.graphics.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioTest {
    @Test fun shaderAndCaption(){
        RuntimeShader(LENS)
        RuntimeShader(WAVE)
        val image=StickerRenderer.caption(EditSpec(0.0,2.0,1.0,false,true,1.0,.5,.5,0,"Hello\nGifpeel",-1,44,.9f,false))
        val bounds=Rect(512,512,0,0)
        for(y in 0..511) for(x in 0..511) if(Color.alpha(image.getPixel(x,y))>0)bounds.union(x,y)
        assertTrue(!bounds.isEmpty && bounds.top>250 && bounds.bottom<505)
    }
    @Test fun links() {
        assertEquals("123",PostImport.postId("From https://x.com/i/status/123?s=5"))
        assertNull(PostImport.postId("https://x.com.invalid/a/status/12"))
    }
}

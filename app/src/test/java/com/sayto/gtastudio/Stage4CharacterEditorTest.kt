package com.sayto.gtastudio

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.core.di.AppContainer
import com.sayto.gtastudio.domain.models.CharacterFileStatus
import com.sayto.gtastudio.features.character.CharacterStudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage4CharacterEditorTest {

    @Test
    fun `CharacterStudioViewModel inspects ANP3 IFP headers and rejects corrupt IFP`(): Unit = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(ctx)
        val vm = CharacterStudioViewModel(
            context = ctx,
            workspaceRepository = container.workspaceRepository,
            activityHistoryRepository = container.activityHistoryRepository,
            dffReader = container.dffReader,
            dffWriter = container.dffWriter,
            txdReader = container.txdReader,
            txdWriter = container.txdWriter,
            textureCodec = container.textureCodec
        )

        val validIfp = File(ctx.cacheDir, "ped_test.ifp")
        val buf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("ANP3".toByteArray(Charsets.US_ASCII))
        buf.putInt(32)
        val nameBytes = ByteArray(24)
        "ped".toByteArray(Charsets.US_ASCII).copyInto(nameBytes)
        buf.put(nameBytes)
        buf.putInt(14)
        validIfp.writeBytes(buf.array())

        vm.onCharacterFileSelected(Uri.fromFile(validIfp))
        for (i in 0 until 40) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.uiState.value.ifpSummary != null) break
            delay(25)
        }
        val summary = vm.uiState.value.ifpSummary
        assertNotNull("Expected IFP summary, statusDetail=${vm.uiState.value.statusDetail}", summary)
        assertEquals("ANP3", summary?.signature)
        assertEquals(14, summary?.animationCount)
        assertEquals("ped", summary?.internalName)
        assertEquals(CharacterFileStatus.RENDERING_UNAVAILABLE, vm.uiState.value.fileStatus)

        val badIfp = File(ctx.cacheDir, "bad_test.ifp").apply { writeBytes(ByteArray(32) { 0 }) }
        vm.onCharacterFileSelected(Uri.fromFile(badIfp))
        for (i in 0 until 40) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.uiState.value.selectedFile?.fileName == "bad_test.ifp") break
            delay(25)
        }
        assertNull(vm.uiState.value.ifpSummary)
        assertEquals(CharacterFileStatus.FORMAT_UNSUPPORTED, vm.uiState.value.fileStatus)
        validIfp.delete()
        badIfp.delete()
        Unit
    }
}

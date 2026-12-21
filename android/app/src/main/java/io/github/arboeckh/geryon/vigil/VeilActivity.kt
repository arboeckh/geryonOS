package io.github.arboeckh.geryon.vigil

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import io.github.arboeckh.geryon.MainActivity
import io.github.arboeckh.geryon.ui.Cross
import io.github.arboeckh.geryon.ui.Daybreak
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A page of stone over Spotify while it loads the song. Its window counts as translucent, so
 * Android keeps Spotify going underneath although nothing of it is seen; and as geryon is then
 * still on the screen, it is allowed to bring its own page back afterwards.
 */
class VeilActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Box(Modifier.fillMaxSize().background(Daybreak.Page), contentAlignment = Alignment.Center) {
                Cross(disc = 190.dp, modifier = Modifier.fillMaxSize())
            }
        }
        lifecycleScope.launch {
            VigilService.loading.first { !it }
            startActivity(Intent(this@VeilActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
    }
}

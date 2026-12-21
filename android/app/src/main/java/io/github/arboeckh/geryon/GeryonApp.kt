package io.github.arboeckh.geryon

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import io.github.arboeckh.geryon.block.BlockRepository
import io.github.arboeckh.geryon.enforce.DomainBlocker
import io.github.arboeckh.geryon.enforce.Enforcer
import io.github.arboeckh.geryon.key.Fido
import io.github.arboeckh.geryon.key.HardwareKeyStore
import io.github.arboeckh.geryon.lists.BlocklistSync
import io.github.arboeckh.geryon.vigil.SongStore

class GeryonApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BlocklistSync.start(this)
        // On a debug build, say in the log what passes between the phone and a security key.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Fido.trace = { Log.d("GeryonKey", it) }
    }

    val blocks: BlockRepository by lazy { BlockRepository(this) }

    /** The hardware key that, once set, alone opens the way down. */
    val hardwareKey: HardwareKeyStore by lazy { HardwareKeyStore(this) }

    /** The songs a prayer can end with. */
    val songs: SongStore by lazy { SongStore(this) }

    /** Every mechanism that carries out the policy. The UI lists these with their setup state. */
    val enforcers: List<Enforcer> by lazy { listOf(DomainBlocker) }
}

val Context.geryon: GeryonApp get() = applicationContext as GeryonApp

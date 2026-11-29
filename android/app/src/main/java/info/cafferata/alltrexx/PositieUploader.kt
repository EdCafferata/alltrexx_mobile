package info.cafferata.alltrexx

import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Stuurt gelogde posities (bijna) real-time door en haalt achterstand in na een onderbreking
 * — port van PositieUploader.swift. Eén verzendronde tegelijk, op volgorde van tijdstip.
 */
object PositieUploader {
    private const val MINIMALE_TUSSENTIJD_MS = 3_000L
    private val netwerk = Executors.newSingleThreadExecutor()
    private val bezig = AtomicBoolean(false)
    @Volatile private var laatstePoging = 0L

    fun nieuwePositie() {
        val nu = System.currentTimeMillis()
        if (nu - laatstePoging < MINIMALE_TUSSENTIJD_MS) return
        laatstePoging = nu
        verstuurOnverzonden()
    }

    fun verstuurOnverzonden() {
        val token = Opslag.token ?: return
        if (!bezig.compareAndSet(false, true)) return
        netwerk.execute {
            try {
                for (e in PositieLogboek.onverzonden()) {
                    try {
                        AlltrexxApi.stuurPositie(token, e)
                        PositieLogboek.markeerVerzonden(e.id)
                    } catch (_: ApiFout.TokenGeweigerd) {
                        // Sleutel verlopen/onbekend: stoppen en de gebruiker opnieuw laten kiezen.
                        android.os.Handler(android.os.Looper.getMainLooper()).post { TrackingService.weigering() }
                        break
                    } catch (_: Exception) {
                        break   // offline of serverfout: later opnieuw (wachtrij blijft staan)
                    }
                }
            } finally {
                bezig.set(false)
            }
        }
    }
}

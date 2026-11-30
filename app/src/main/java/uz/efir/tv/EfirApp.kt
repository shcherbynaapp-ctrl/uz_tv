package uz.efir.tv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import uz.efir.tv.data.CrashReporter
import uz.efir.tv.data.Repository
import uz.efir.tv.work.Reminders
import uz.efir.tv.work.ScanWorker

class EfirApp : Application(), ImageLoaderFactory {
    lateinit var repository: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        Lang.init(this)
        CrashReporter.install(this)
        repository = Repository(this)
        Reminders.createChannel(this)
        ScanWorker.schedule(this, repository.prefs.settings.value.backgroundCheck)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(SvgDecoder.Factory()) }
            .crossfade(true)
            // Апаратні bitmap на деяких пристроях показуються як чорні квадрати з шумом.
            .allowHardware(false)
            .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.2).build() }
            .diskCache {
                coil.disk.DiskCache.Builder().directory(cacheDir.resolve("logos")).maxSizeBytes(80L * 1024 * 1024).build()
            }
            // Логотипи кешуємо незалежно від заголовків сервера, щоб вони були і без інтернету.
            .respectCacheHeaders(false)
            .build()

    companion object {
        lateinit var instance: EfirApp
            private set
        val repo: Repository get() = instance.repository
    }
}

package com.profegarci.widgetbcv

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.regex.Pattern
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class BcvWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_ACTUALIZAR = "com.profegarci.widgetbcv.ACTUALIZAR"
        private const val PREFS = "bcv_prefs"
        private const val KEY_VALOR = "ultimo_valor"
        private const val KEY_FECHA = "ultima_fecha"
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            pintarWidget(context, manager, id, leerValorGuardado(context))
        }
        verificarYActualizar(context, forzar = false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_ACTUALIZAR) {
            verificarYActualizar(context, forzar = true)
        }
    }

    private fun pintarWidget(context: Context, manager: AppWidgetManager, id: Int, texto: String) {
        val views = RemoteViews(context.packageName, R.layout.widget_bcv)
        views.setTextViewText(R.id.tv_valor, texto)

        val intent = Intent(context, BcvWidgetProvider::class.java).apply {
            action = ACTION_ACTUALIZAR
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
        manager.updateAppWidget(id, views)
    }

    private fun actualizarTodos(context: Context, texto: String) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, BcvWidgetProvider::class.java))
        for (id in ids) {
            pintarWidget(context, manager, id, texto)
        }
    }

    private fun leerValorGuardado(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_VALOR, "951") ?: "951"
    }

    private fun verificarYActualizar(context: Context, forzar: Boolean) {
        val cal = Calendar.getInstance()
        val diaSemana = cal.get(Calendar.DAY_OF_WEEK)
        val esFinDeSemana = (diaSemana == Calendar.SATURDAY || diaSemana == Calendar.SUNDAY)

        // Sábado y domingo: no cambia el valor del dólar
        if (esFinDeSemana && !forzar) return

        val hoy = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH) + 1}-${cal.get(Calendar.DAY_OF_MONTH)}"
        val hora = cal.get(Calendar.HOUR_OF_DAY)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ultimaFecha = prefs.getString(KEY_FECHA, "")

        if (!forzar && (hora < 18 || ultimaFecha == hoy)) return

        thread {
            val nuevoValor = obtenerTasaBcv()
            if (nuevoValor != null) {
                prefs.edit()
                    .putString(KEY_VALOR, nuevoValor)
                    .putString(KEY_FECHA, hoy)
                    .apply()
                actualizarTodos(context, nuevoValor)
            } else {
                // Sin internet: conserva el último valor guardado
                actualizarTodos(context, leerValorGuardado(context))
            }
        }
    }

    private fun obtenerTasaBcv(): String? {
        return try {
            // Aceptar certificado del BCV sin errores SSL en Android
            val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(c: Array<out X509Certificate>?, t: String?) {}
                override fun checkServerTrusted(c: Array<out X509Certificate>?, t: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            })
            val sc = SSLContext.getInstance("SSL")
            sc.init(null, trustAll, SecureRandom())

            val url = URL("https://www.bcv.org.ve/")
            val conn = url.openConnection() as HttpsURLConnection
            conn.sslSocketFactory = sc.socketFactory
            conn.setHostnameVerifier { _, _ -> true }
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            conn.connectTimeout = 10000
            conn.readTimeout = 10000

            val reader = BufferedReader(InputStreamReader(conn.inputStream))
            val html = reader.readText()
            reader.close()

            // Busca el bloque <div id="dolar">...<strong>951,45</strong>
            val pattern = Pattern.compile("id=\"dolar\"[\\s\\S]*?<strong>\\s*([0-9.,]+)\\s*</strong>")
            val matcher = pattern.matcher(html)
            if (matcher.find()) {
                val raw = matcher.group(1) ?: return null
                val limpio = raw.replace(".", "").replace(",", ".")
                limpio.toDouble().roundToInt().toString()
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
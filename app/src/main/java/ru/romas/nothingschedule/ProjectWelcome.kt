package ru.romas.nothingschedule

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

object ProjectWelcome {
    const val CONTACT = "@romagaz67"
    const val DURATION_MS = 5000L
    const val INVITATION = "Нашли баг, есть идея или просто хотите поделиться впечатлениями? Напишите в Telegram."
    @JvmStatic fun create(ui: ScreenUi, okay: TextView): View {
        val scroll = ScrollView(ui.context)
        scroll.isFillViewport = true
        val body = ui.column()
        body.gravity = Gravity.CENTER_VERTICAL
        ui.pad(body,24,28,24,28)
        scroll.addView(body)
        val card = ui.column()
        ui.pad(card,22,24,22,22)
        card.background = ui.theme.hero()
        body.addView(card)
        card.addView(ui.symbol("mark",ui.theme.accent),LinearLayout.LayoutParams(ui.dp(42),ui.dp(32)))
        ui.gap(card,12)
        card.addView(ui.title("Расписание АКТ",36))
        ui.gap(card,9)
        card.addView(ui.text("Сделано с любовью от канала «Ищу тебя АКТ»",20,ui.theme.text,ui.theme.headline))
        ui.gap(card,18)
        ui.rule(card)
        ui.gap(card,16)
        card.addView(ui.text(INVITATION,15,ui.theme.muted,null))
        ui.gap(card,8)
        card.addView(ui.text(CONTACT,18,ui.theme.accent,ui.theme.numeric))
        ui.gap(body,20)
        body.addView(okay)
        return scroll
    }
    @JvmStatic fun openTelegram(context: Context) {
        val chat = Uri.parse("https://t.me/" + CONTACT.substring(1))
        try { context.startActivity(Intent(Intent.ACTION_VIEW,chat)) }
        catch (_: ActivityNotFoundException) {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Telegram",CONTACT))
            Toast.makeText(context,"$CONTACT скопирован",Toast.LENGTH_SHORT).show()
        }
    }
}

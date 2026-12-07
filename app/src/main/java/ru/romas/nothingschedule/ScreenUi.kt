package ru.romas.nothingschedule

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.TextView

class ScreenUi(@JvmField val context: Activity, theme: Int) {
    @JvmField val theme = ThemeCatalog.get(context,theme)
    private val scale = Preferences.textScale(context)
    fun dp(value: Float) = ThemeCatalog.dp(context,value)
    fun dp(value: Int) = dp(value.toFloat())
    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    fun row() = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    fun pad(view: View,left: Int,top: Int,right: Int,bottom: Int) =
        view.setPaddingRelative(dp(left),dp(top),dp(right),dp(bottom))
    fun text(value: String,size: Float,color: Int,face: Typeface?): TextView = TextView(context).apply {
        text = if (theme.isAleksey()) AlekseyTypography.styled(value) else value
        setTextColor(color)
        textSize = size * scale
        includeFontPadding = true
        if (face != null) typeface = face
    }
    fun text(value: String,size: Int,color: Int,face: Typeface?) = text(value,size.toFloat(),color,face)
    fun title(value: String,size: Int) = text(value,size,theme.text,theme.headline).apply {
        if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }
    fun label(value: String,color: Int) = text(if (theme.index == 0) value.uppercase(Schedule.RU) else value,11,color,theme.numeric).apply {
        letterSpacing = if (theme.index == 0) 0.075f else 0.025f
    }
    fun action(value: String,selected: Boolean,click: Runnable) =
        text(value,13,if (selected) theme.onAccent else theme.text,Typeface.create("sans-serif-medium",Typeface.NORMAL)).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            pad(this,8,6,8,6)
            isSelected = selected
            background = ripple(theme.surface(if (selected) theme.accent else theme.chip,theme.corner,false))
            setOnClickListener { click.run() }
        }
    fun ripple(content: Drawable): Drawable = RippleDrawable(ColorStateList.valueOf(if (theme.light) 0x18000000 else 0x32FFFFFF),
        content,theme.surface(Color.WHITE,theme.corner,false))
    fun gap(layout: LinearLayout,height: Int) = layout.addView(View(context),LinearLayout.LayoutParams(1,dp(height)))
    fun rule(layout: LinearLayout) {
        val line = View(context).apply { setBackgroundColor(theme.line) }
        layout.addView(line,LinearLayout.LayoutParams(-1,dp(1)))
    }
    fun grow(row: LinearLayout,view: View) = row.addView(view,LinearLayout.LayoutParams(0,-2,1f))
    fun icon(row: LinearLayout,name: String,description: String,click: Runnable) {
        val view = Symbol(name,theme.text).apply {
            contentDescription = description
            background = ripple(theme.surface(theme.chip,24f,false))
            setOnClickListener { click.run() }
        }
        row.addView(view,LinearLayout.LayoutParams(dp(48),dp(48)))
    }
    fun symbol(name: String,color: Int): View = Symbol(name,color).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    fun prepareWindow(root: View) {
        val window = context.window
        window.decorView
        if (theme.isGlass()) root.background = context.getDrawable(R.drawable.glass_backdrop)
        else root.setBackgroundColor(theme.app)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            if (Build.VERSION.SDK_INT < 35) {
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = Color.TRANSPARENT
            }
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (theme.light) mask else 0,mask)
            root.setOnApplyWindowInsetsListener { view,insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                insets
            }
            root.requestApplyInsets()
        } else {
            window.statusBarColor = theme.app
            window.navigationBarColor = theme.app
            root.systemUiVisibility = if (theme.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        }
    }
    private inner class Symbol(private val name: String,color: Int) : View(this@ScreenUi.context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.7f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = minOf(dp(24),width,height).toFloat()
            canvas.save()
            canvas.translate((width-size)/2,(height-size)/2)
            canvas.scale(size/24,size/24)
            fun line(x: Int,y: Int,ex: Int,ey: Int) = canvas.drawLine(x.toFloat(),y.toFloat(),ex.toFloat(),ey.toFloat(),paint)
            fun rect(x: Int,y: Int,ex: Int,ey: Int,r: Int) = canvas.drawRoundRect(x.toFloat(),y.toFloat(),ex.toFloat(),ey.toFloat(),r.toFloat(),r.toFloat(),paint)
            when(name) {
                "calendar" -> { rect(3,5,21,21,3); line(3,10,21,10); line(8,3,8,7); line(16,3,16,7); line(8,15,15,15) }
                "widgets" -> { rect(3,3,10,10,2); rect(14,3,21,10,2); rect(3,14,10,21,2); rect(14,14,21,21,2) }
                "settings" -> for (i in 0..2) {
                    val y = 6 + 6*i
                    val handle = if (i == 1) 15 else 8
                    line(4,y,handle-2,y)
                    canvas.drawCircle(handle.toFloat(),y.toFloat(),2f,paint)
                    line(handle+2,y,20,y)
                }
                "refresh" -> { canvas.drawArc(4f,4f,20f,20f,-35f,285f,false,paint); path(canvas,13,8,19,8,19,3) }
                "back" -> path(canvas,14,5,7,12,14,19)
                "next" -> path(canvas,10,5,17,12,10,19)
                "mark" -> {
                    paint.style = Paint.Style.FILL
                    for (y in 0..2) for (x in 0..2) if (x != 1 || y != 1) canvas.drawCircle((5+x*7).toFloat(),(5+y*7).toFloat(),2.2f,paint)
                    paint.style = Paint.Style.STROKE
                }
            }
            canvas.restore()
        }
        private fun path(canvas: Canvas,x: Int,y: Int,mx: Int,my: Int,ex: Int,ey: Int) {
            val path = Path().apply { moveTo(x.toFloat(),y.toFloat()); lineTo(mx.toFloat(),my.toFloat()); lineTo(ex.toFloat(),ey.toFloat()) }
            canvas.drawPath(path,paint)
        }
    }
}

package com.clipsave.app

import android.app.Activity
import android.app.Dialog
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.TextView

/** The app's one popup style: a slide-up sheet with a quiet button and a red main button. */
fun Activity.showSheet(
    title: String,
    text: String,
    quiet: String,
    primary: String,
    onQuiet: () -> Unit = {},
    onDismiss: () -> Unit = {},
    onPrimary: () -> Unit,
) {
    val sheet = Dialog(this, R.style.Sheet)
    sheet.setContentView(R.layout.sheet)
    sheet.findViewById<TextView>(R.id.sheet_title).text = title
    sheet.findViewById<TextView>(R.id.sheet_text).text = text
    sheet.findViewById<Button>(R.id.sheet_quiet).apply {
        this.text = quiet
        setOnClickListener { sheet.dismiss(); onQuiet() }
    }
    sheet.findViewById<Button>(R.id.sheet_primary).apply {
        this.text = primary
        setOnClickListener { sheet.dismiss(); onPrimary() }
    }
    sheet.setCanceledOnTouchOutside(true)
    sheet.setOnCancelListener { onDismiss() }
    sheet.window?.apply {
        setGravity(Gravity.BOTTOM)
        setLayout(MATCH_PARENT, WRAP_CONTENT)
        if (Build.VERSION.SDK_INT >= 30) {
            // Run the sheet's colour down behind the navigation bar instead of stopping above it.
            attributes = attributes.apply { fitInsetsTypes = 0 }
            setDecorFitsSystemWindows(false)
            val content = sheet.findViewById<View>(R.id.sheet_root)
            val bottom = content.paddingBottom
            content.setOnApplyWindowInsetsListener { v, insets ->
                val nav = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, bottom + nav)
                insets
            }
        }
    }
    sheet.show()
}

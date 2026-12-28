package com.sloptractor.aifeed

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast

/** A settings screen opened from [MainActivity], with a title and a back button. */
abstract class SubScreenActivity(
    private val layoutId: Int,
    private val titleId: Int,
) : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(layoutId)
        setTitle(titleId)
        findViewById<TextView>(R.id.screen_title).setText(titleId)
        onClick(R.id.back) { finish() }
    }

    protected fun onClick(viewId: Int, action: () -> Unit) {
        findViewById<View>(viewId).setOnClickListener { action() }
    }

    protected fun setVisible(viewId: Int, visible: Boolean) {
        findViewById<View>(viewId).visibility = if (visible) View.VISIBLE else View.GONE
    }

    protected fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

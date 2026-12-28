package com.sloptractor.aifeed

import android.os.Bundle
import android.widget.EditText

class KeywordsActivity : SubScreenActivity(R.layout.activity_keywords, R.string.keywords_header) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = KeywordStore(this)
        val input = findViewById<EditText>(R.id.keywords_input)
        input.setText(store.getRawKeywordsText())
        onClick(R.id.save_keywords) {
            store.saveRawKeywordsText(input.text.toString())
            toast(getString(R.string.keywords_saved))
            finish()
        }
        onClick(R.id.reset_keywords) {
            input.setText(store.resetToDefaults().joinToString("\n"))
            toast(getString(R.string.keywords_saved))
        }
    }
}

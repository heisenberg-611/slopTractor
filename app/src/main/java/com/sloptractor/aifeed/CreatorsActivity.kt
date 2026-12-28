package com.sloptractor.aifeed

import android.app.AlertDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView

class CreatorsActivity : SubScreenActivity(R.layout.activity_creators, R.string.creators_header) {

    private lateinit var store: CreatorBlocklistStore
    private lateinit var search: EditText
    private val adapter = RowAdapter(R.layout.row_creator, ::bindCreator)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CreatorBlocklistStore(this)
        findViewById<ListView>(R.id.list).adapter = adapter
        search = findViewById(R.id.search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = showCreators()
        })
        onClick(R.id.clear_creators) { confirmClear() }
    }

    override fun onResume() {
        super.onResume()
        showCreators()
    }

    private fun showCreators() {
        val all = store.getAll()
        val query = search.text.toString().trim().removePrefix("@")
        val shown = all.filter { it.handle.contains(query, ignoreCase = true) }
        adapter.items = shown

        findViewById<TextView>(R.id.empty)
            .setText(if (all.isEmpty()) R.string.creators_empty else R.string.creators_no_result)
        setVisible(R.id.empty, shown.isEmpty())
        setVisible(R.id.search, all.isNotEmpty())
        setVisible(R.id.clear_creators, all.isNotEmpty())
    }

    private fun bindCreator(row: View, creator: BlockedCreator) {
        val handle = getString(R.string.creator_handle, creator.handle)
        row.findViewById<TextView>(R.id.creator_handle).text = handle
        row.findViewById<TextView>(R.id.creator_app).text = creator.app.displayName
        row.findViewById<Button>(R.id.remove_creator).apply {
            contentDescription = getString(R.string.remove_creator_description, handle)
            setOnClickListener {
                store.remove(creator)
                showCreators()
                toast(getString(R.string.creator_removed, creator.handle))
            }
        }
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle(R.string.clear_creators_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.clear_creators) { _, _ ->
                store.clear()
                showCreators()
            }
            .show()
    }
}

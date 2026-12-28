package com.sloptractor.aifeed

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter

/** Shows [items] in a ListView. Rows are recycled, so [bind] must set every field. */
class RowAdapter<T : Any>(
    private val rowLayout: Int,
    private val bind: (View, T) -> Unit,
) : BaseAdapter() {

    var items: List<T> = emptyList()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    override fun getCount(): Int = items.size
    override fun getItem(position: Int): T = items[position]
    override fun getItemId(position: Int): Long = position.toLong()

    // Rows are not clickable themselves, only the buttons in them.
    override fun areAllItemsEnabled(): Boolean = false
    override fun isEnabled(position: Int): Boolean = false

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView ?: LayoutInflater.from(parent.context).inflate(rowLayout, parent, false)
        bind(row, items[position])
        return row
    }
}

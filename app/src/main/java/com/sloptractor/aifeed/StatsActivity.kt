package com.sloptractor.aifeed

import android.os.Bundle
import android.widget.ListView
import android.widget.TextView

class StatsActivity : SubScreenActivity(R.layout.activity_stats, R.string.stats_header) {

    private lateinit var store: RuleStatsStore
    private val adapter = RowAdapter<RuleStat>(R.layout.row_stat) { row, stat ->
        row.findViewById<TextView>(R.id.stat_rule).text = stat.ruleKey
        row.findViewById<TextView>(R.id.stat_counts).text =
            getString(R.string.stats_counts, stat.skips, stat.keeps, stat.autoSkips)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = RuleStatsStore(this)
        findViewById<ListView>(R.id.list).adapter = adapter
        onClick(R.id.reset_counters) {
            store.reset()
            showStats()
        }
    }

    override fun onResume() {
        super.onResume()
        showStats()
    }

    private fun showStats() {
        val stats = store.getAllStats()
        adapter.items = stats
        setVisible(R.id.empty, stats.isEmpty())
        setVisible(R.id.reset_counters, stats.isNotEmpty())
    }
}

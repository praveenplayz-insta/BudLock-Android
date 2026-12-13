package com.budlock.demo

import android.app.Activity
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/**
 * Small pop-up opened by the Find buds button. It searches once (about 8 seconds), lists the
 * buds it finds by name, and connects to the one you tap.
 */
class PickBudsActivity : Activity() {

    private val names = ArrayList<String>()
    private var items: List<FoundBuds> = emptyList()
    private lateinit var listAdapter: ArrayAdapter<String>
    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = TextView(this).apply {
            text = "Connect to which buds?"
            textSize = 18f
            setPadding(40, 32, 40, 8)
        }
        statusView = TextView(this).apply {
            text = "Searching nearby (about 8 seconds)..."
            setPadding(40, 0, 40, 16)
        }
        listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, names)
        val list = ListView(this)
        list.adapter = listAdapter
        list.setOnItemClickListener { _, _, position, _ ->
            if (position < items.size) {
                ListenerService.instance?.connectTo(items[position].address)
                finish()
            }
        }
        val cancel = Button(this).apply {
            text = "Cancel"
            setOnClickListener { finish() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(statusView)
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(cancel)
        })
    }

    override fun onStart() {
        super.onStart()
        val svc = ListenerService.instance
        if (svc == null) {
            statusView.text = "BudLock is not running. Turn Bluetooth on and try again."
            return
        }
        svc.startSearch(
            { list -> show(list) },
            { done() }
        )
    }

    override fun onStop() {
        ListenerService.instance?.clearSearchListeners()
        super.onStop()
    }

    private fun show(list: List<FoundBuds>) {
        items = list
        names.clear()
        for (f in list) names.add(f.name)
        listAdapter.notifyDataSetChanged()
        statusView.text = "Tap the buds you want to connect to."
    }

    private fun done() {
        statusView.text = if (items.isEmpty()) {
            "No buds found. Is BudLock running on the phone that holds them?"
        } else {
            "Tap the buds you want to connect to."
        }
    }
}

package com.meshkat.medremind

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton

class MainActivity : AppCompatActivity() {

    private var list: MutableList<Med> = mutableListOf()
    private lateinit var adapter: MedAdapter
    private lateinit var empty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notif.ensureChannel(this)
        empty = findViewById(R.id.empty)
        adapter = MedAdapter()
        val rv = findViewById<RecyclerView>(R.id.list)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter
        findViewById<MaterialButton>(R.id.add).setOnClickListener { showAdd() }
        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        list = Store.load(this)
        adapter.notifyDataSetChanged()
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun askPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(ALARM_SERVICE) as AlarmManager
            val p = getSharedPreferences("app", MODE_PRIVATE)
            if (!am.canScheduleExactAlarms() && !p.getBoolean("asked", false)) {
                p.edit().putBoolean("asked", true).apply()
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                )
            }
        }
    }

    private fun showAdd() {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_add, null)
        val name = v.findViewById<EditText>(R.id.name)
        val dose = v.findViewById<EditText>(R.id.dose)
        val tp = v.findViewById<TimePicker>(R.id.time)
        AlertDialog.Builder(this)
            .setTitle(R.string.add_title)
            .setView(v)
            .setPositiveButton(R.string.save) { _, _ ->
                val n = name.text.toString().trim()
                if (n.isEmpty()) {
                    Toast.makeText(this, R.string.need_name, Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val all = Store.load(this)
                val m = Med(Store.nextId(all), n, dose.text.toString().trim(), tp.hour, tp.minute)
                all.add(m)
                Store.save(this, all)
                Scheduler.schedule(this, m)
                reload()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(m: Med) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_title)
            .setMessage(m.name)
            .setPositiveButton(R.string.delete) { _, _ ->
                Scheduler.cancel(this, m.id)
                NotificationManagerCompat.from(this).cancel(m.id)
                val all = Store.load(this)
                all.removeAll { it.id == m.id }
                Store.save(this, all)
                reload()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    inner class MedAdapter : RecyclerView.Adapter<MedAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val name: TextView = v.findViewById(R.id.name)
            val info: TextView = v.findViewById(R.id.info)
            val taken: MaterialButton = v.findViewById(R.id.taken)
            val del: MaterialButton = v.findViewById(R.id.del)
        }

        override fun onCreateViewHolder(p: ViewGroup, t: Int) =
            VH(LayoutInflater.from(p.context).inflate(R.layout.item_med, p, false))

        override fun getItemCount() = list.size

        override fun onBindViewHolder(h: VH, i: Int) {
            val m = list[i]
            h.name.text = m.name
            h.info.text = (if (m.dose.isEmpty()) "" else m.dose + "  •  ") + Store.fmt(m.hour, m.minute)
            val done = m.takenDate == Store.today()
            h.taken.setText(if (done) R.string.taken_done else R.string.taken)
            h.taken.isEnabled = !done
            h.taken.setOnClickListener {
                val all = Store.load(this@MainActivity)
                all.firstOrNull { it.id == m.id }?.takenDate = Store.today()
                Store.save(this@MainActivity, all)
                NotificationManagerCompat.from(this@MainActivity).cancel(m.id)
                reload()
            }
            h.del.setOnClickListener { confirmDelete(m) }
        }
    }
}

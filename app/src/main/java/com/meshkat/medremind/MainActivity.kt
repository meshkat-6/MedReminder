package com.meshkat.medremind

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File
import java.io.FileOutputStream

data class Draft(
    val editId: Int,
    val name: String,
    val doseSel: Int,
    val doseOther: String,
    val stock: String,
    val hour: Int,
    val minute: Int,
    val tMask: Int,
    val photo: String
)

data class Slot(val med: Med, val idx: Int) {
    val minute: Int get() = med.times[idx]
}

class SlotVH(v: View) : RecyclerView.ViewHolder(v) {
    val card: MaterialCardView = v as MaterialCardView
    val photo: ImageView = v.findViewById(R.id.photo)
    val name: TextView = v.findViewById(R.id.name)
    val info: TextView = v.findViewById(R.id.info)
    val stock: TextView = v.findViewById(R.id.stock)
    val done: TextView = v.findViewById(R.id.done)
    val warn: TextView = v.findViewById(R.id.warn)
    val take: MaterialButton = v.findViewById(R.id.take)
    val row2: View = v.findViewById(R.id.row2)
    val snooze: MaterialButton = v.findViewById(R.id.snooze)
    val buy: MaterialButton = v.findViewById(R.id.buy)

    init {
        val c = v.context
        done.background = Ui.bg(c, Ui.OK_BG, 8)
        warn.background = Ui.bg(c, Ui.WARN_BG, 10)
        photo.background = Ui.bg(c, Ui.PHOTO_BG, 10)
        photo.clipToOutline = true
    }
}

object Ui {
    val PRIMARY: Int = Color.parseColor("#1565C0")
    val WHITE: Int = Color.WHITE
    val SBD: Int = Color.parseColor("#BBD3EE")
    val BD: Int = Color.parseColor("#E0E0E0")
    val HL: Int = Color.parseColor("#E3F0FC")
    val OK_BG: Int = Color.parseColor("#E6F4EA")
    val WARN_BG: Int = Color.parseColor("#FDECEA")
    val PHOTO_BG: Int = Color.parseColor("#D6E6F7")
    val TX2: Int = Color.parseColor("#555555")

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun bg(c: Context, color: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(c, r).toFloat()
        return g
    }

    fun chip(b: MaterialButton, on: Boolean) {
        b.backgroundTintList = ColorStateList.valueOf(if (on) PRIMARY else WHITE)
        b.setTextColor(if (on) WHITE else PRIMARY)
        b.strokeColor = ColorStateList.valueOf(SBD)
        b.strokeWidth = if (on) 0 else dp(b.context, 1)
    }

    fun decode(path: String, req: Int): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, o)
            var s = 1
            while (o.outWidth / (s * 2) >= req && o.outHeight / (s * 2) >= req) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            BitmapFactory.decodeFile(path, o2)
        } catch (e: Exception) {
            null
        }
    }
}

class MainActivity : AppCompatActivity() {

    private var rows: List<Any> = emptyList()
    private lateinit var adapter: RowAdapter
    private lateinit var empty: TextView
    private lateinit var progressCard: View
    private lateinit var progressText: TextView
    private lateinit var progressBar: LinearProgressIndicator

    private var pendingPhoto: String = ""
    private var photoPreview: ImageView? = null
    private var editorDialog: AlertDialog? = null

    private fun draftPrefs() = getSharedPreferences("draft", MODE_PRIVATE)

    private val cam = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        onPhoto(bmp)
    }

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        onPhoto(if (uri != null) loadUri(uri) else null)
    }

    private fun loadUri(uri: Uri): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / (s * 2) >= 800 && o.outHeight / (s * 2) >= 800) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
            if (bmp != null) {
                var deg = 0
                try {
                    contentResolver.openInputStream(uri)?.use {
                        val ex = ExifInterface(it)
                        val ori = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                        deg = if (ori == ExifInterface.ORIENTATION_ROTATE_90) 90
                        else if (ori == ExifInterface.ORIENTATION_ROTATE_180) 180
                        else if (ori == ExifInterface.ORIENTATION_ROTATE_270) 270
                        else 0
                    }
                } catch (e: Exception) {
                }
                if (deg != 0) {
                    val mx = Matrix()
                    mx.postRotate(deg.toFloat())
                    bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, mx, true)
                }
            }
            bmp
        } catch (e: Exception) {
            null
        }
    }

    private fun onPhoto(bmp: Bitmap?) {
        var photo: String? = null
        if (bmp != null) {
            val dir = File(filesDir, "photos")
            dir.mkdirs()
            val f = File(dir, "med_" + System.currentTimeMillis() + ".jpg")
            FileOutputStream(f).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            photo = f.absolutePath
        }
        val dp = draftPrefs()
        if (editorDialog?.isShowing == true) {
            if (photo != null && bmp != null) {
                pendingPhoto = photo
                val pv = photoPreview
                if (pv != null) {
                    pv.setImageBitmap(bmp)
                    pv.visibility = View.VISIBLE
                }
            }
            dp.edit().clear().commit()
        } else if (dp.getBoolean("has", false)) {
            val editId = dp.getInt("editId", -1)
            val dr = Draft(
                editId,
                dp.getString("name", "") ?: "",
                dp.getInt("doseSel", 0),
                dp.getString("doseOther", "") ?: "",
                dp.getString("stock", "") ?: "",
                dp.getInt("hour", 8),
                dp.getInt("minute", 0),
                dp.getInt("tMask", 0),
                photo ?: (dp.getString("photo", "") ?: "")
            )
            dp.edit().clear().commit()
            val em = if (editId >= 0) Store.load(this).firstOrNull { it.id == editId } else null
            showEditor(em, dr)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notif.ensureChannel(this)
        empty = findViewById(R.id.empty)
        progressCard = findViewById(R.id.progressCard)
        progressText = findViewById(R.id.progressText)
        progressBar = findViewById(R.id.progressBar)
        progressCard.background = Ui.bg(this, Ui.HL, 14)
        adapter = RowAdapter()
        val rv = findViewById<RecyclerView>(R.id.list)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter
        findViewById<MaterialButton>(R.id.add).setOnClickListener { showEditor(null) }
        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun toast(res: Int) {
        Toast.makeText(this, res, Toast.LENGTH_LONG).show()
    }

    private fun reload() {
        val meds = Store.load(this)
        val slots = mutableListOf<Slot>()
        meds.forEach { m ->
            for (i in m.times.indices) slots.add(Slot(m, i))
        }
        slots.sortBy { (it.minute - 240 + 1440) % 1440 }
        val list = mutableListOf<Any>()
        var last = ""
        slots.forEach { s ->
            val g = Store.group(s.minute / 60)
            if (g != last) {
                list.add(g)
                last = g
            }
            list.add(s)
        }
        rows = list
        val total = slots.size
        val done = slots.count { Store.isTaken(it.med, it.idx) }
        progressCard.visibility = if (total == 0) View.GONE else View.VISIBLE
        empty.visibility = if (total == 0) View.VISIBLE else View.GONE
        progressText.text = getString(R.string.progress, Store.bn(total.toString()), Store.bn(done.toString()))
        progressBar.max = if (total == 0) 1 else total
        progressBar.setProgressCompat(done, false)
        adapter.notifyDataSetChanged()
    }

    private fun askPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val p = getSharedPreferences("app", MODE_PRIVATE)
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        var exactOk = true
        if (Build.VERSION.SDK_INT >= 31) {
            exactOk = am.canScheduleExactAlarms()
            if (!exactOk && !p.getBoolean("asked", false)) {
                p.edit().putBoolean("asked", true).apply()
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                )
            }
        }
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (exactOk && !pm.isIgnoringBatteryOptimizations(packageName) && !p.getBoolean("askedBatt", false)) {
            p.edit().putBoolean("askedBatt", true).apply()
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        }
    }

    private fun showEditor(edit: Med?, draft: Draft? = null) {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_add, null)
        val name = v.findViewById<EditText>(R.id.name)
        val stock = v.findViewById<EditText>(R.id.stock)
        val doseOther = v.findViewById<EditText>(R.id.doseOther)
        val tp = v.findViewById<TimePicker>(R.id.time)
        val photoBtn = v.findViewById<MaterialButton>(R.id.photoBtn)
        val pv = v.findViewById<ImageView>(R.id.photoPreview)
        val doseBtns = intArrayOf(R.id.d1, R.id.d2, R.id.dHalf, R.id.dOther).map { v.findViewById<MaterialButton>(it) }
        val tBtns = intArrayOf(R.id.tMorning, R.id.tNoon, R.id.tNight, R.id.tCustom).map { v.findViewById<MaterialButton>(it) }
        val tSel = BooleanArray(4)
        var doseSel = 0
        photoPreview = pv
        pendingPhoto = ""

        if (edit != null) {
            name.setText(edit.name)
            stock.setText(Store.plain(edit.stock))
            if (edit.doseAmt == 1.0) {
                doseSel = 0
            } else if (edit.doseAmt == 2.0) {
                doseSel = 1
            } else if (edit.doseAmt == 0.5) {
                doseSel = 2
            } else {
                doseSel = 3
                doseOther.setText(Store.plain(edit.doseAmt))
            }
            edit.times.forEach { t ->
                if (t == 480) {
                    tSel[0] = true
                } else if (t == 840) {
                    tSel[1] = true
                } else if (t == 1260) {
                    tSel[2] = true
                } else {
                    tSel[3] = true
                    tp.hour = t / 60
                    tp.minute = t % 60
                }
            }
            if (edit.photo.isNotEmpty()) {
                val b = Ui.decode(edit.photo, 400)
                if (b != null) {
                    pv.setImageBitmap(b)
                    pv.visibility = View.VISIBLE
                    pendingPhoto = edit.photo
                }
            }
        }

        if (draft != null) {
            name.setText(draft.name)
            stock.setText(draft.stock)
            doseSel = draft.doseSel
            doseOther.setText(draft.doseOther)
            for (i in 0..3) tSel[i] = ((draft.tMask shr i) and 1) == 1
            tp.hour = draft.hour
            tp.minute = draft.minute
            pendingPhoto = ""
            pv.visibility = View.GONE
            if (draft.photo.isNotEmpty()) {
                val b = Ui.decode(draft.photo, 400)
                if (b != null) {
                    pv.setImageBitmap(b)
                    pv.visibility = View.VISIBLE
                    pendingPhoto = draft.photo
                }
            }
        }

        fun refresh() {
            doseBtns.forEachIndexed { i, b -> Ui.chip(b, i == doseSel) }
            doseOther.visibility = if (doseSel == 3) View.VISIBLE else View.GONE
            tBtns.forEachIndexed { i, b -> Ui.chip(b, tSel[i]) }
            tp.visibility = if (tSel[3]) View.VISIBLE else View.GONE
        }
        doseBtns.forEachIndexed { i, b ->
            b.setOnClickListener {
                doseSel = i
                refresh()
            }
        }
        tBtns.forEachIndexed { i, b ->
            b.setOnClickListener {
                tSel[i] = !tSel[i]
                refresh()
            }
        }
        fun saveDraft() {
            var mask = 0
            if (tSel[0]) mask = mask or 1
            if (tSel[1]) mask = mask or 2
            if (tSel[2]) mask = mask or 4
            if (tSel[3]) mask = mask or 8
            val e = draftPrefs().edit()
            e.putBoolean("has", true)
            e.putInt("editId", if (edit != null) edit.id else -1)
            e.putString("name", name.text.toString())
            e.putInt("doseSel", doseSel)
            e.putString("doseOther", doseOther.text.toString())
            e.putString("stock", stock.text.toString())
            e.putInt("hour", tp.hour)
            e.putInt("minute", tp.minute)
            e.putInt("tMask", mask)
            e.putString("photo", pendingPhoto)
            e.commit()
        }
        photoBtn.setOnClickListener {
            saveDraft()
            cam.launch(null)
        }
        val gal = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        gal.text = "গ্যালারি থেকে নিন"
        gal.textSize = 17f
        gal.insetTop = 0
        gal.insetBottom = 0
        val galParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52))
        galParams.topMargin = Ui.dp(this, 8)
        val galParent = photoBtn.parent as ViewGroup
        galParent.addView(gal, galParent.indexOfChild(photoBtn) + 1, galParams)
        gal.setOnClickListener {
            saveDraft()
            pick.launch("image/*")
        }
        refresh()

        val builder = AlertDialog.Builder(this)
            .setTitle(if (edit == null) R.string.add_title else R.string.edit_title)
            .setView(v)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
        if (edit != null) builder.setNeutralButton(R.string.delete, null)
        val d = builder.create()
        editorDialog = d
        d.setOnDismissListener {
            if (editorDialog === d) editorDialog = null
        }
        d.show()

        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val n = name.text.toString().trim()
            if (n.isEmpty()) {
                toast(R.string.need_name)
                return@setOnClickListener
            }
            val st = Store.parseNum(stock.text.toString())
            if (st == null || st < 0) {
                toast(R.string.need_stock)
                return@setOnClickListener
            }
            val times = mutableListOf<Int>()
            if (tSel[0]) times.add(480)
            if (tSel[1]) times.add(840)
            if (tSel[2]) times.add(1260)
            if (tSel[3]) times.add(tp.hour * 60 + tp.minute)
            val ts = times.distinct().sorted()
            if (ts.isEmpty()) {
                toast(R.string.need_time)
                return@setOnClickListener
            }
            var amt = 1.0
            var label = "১টি"
            if (doseSel == 1) {
                amt = 2.0
                label = "২টি"
            } else if (doseSel == 2) {
                amt = 0.5
                label = "আধা"
            } else if (doseSel == 3) {
                val o = Store.parseNum(doseOther.text.toString())
                if (o == null || o <= 0) {
                    toast(R.string.need_dose)
                    return@setOnClickListener
                }
                amt = o
                label = Store.fmtNum(o) + "টি"
            }
            val all = Store.load(this)
            if (edit == null) {
                val m = Med(Store.nextId(all), n, label, amt, ts, st, pendingPhoto)
                all.add(m)
                Store.save(this, all)
                Scheduler.scheduleMed(this, m)
            } else {
                val m = all.firstOrNull { it.id == edit.id }
                if (m != null) {
                    Scheduler.cancelMed(this, m.id)
                    val same = ts == m.times
                    m.name = n
                    m.doseLabel = label
                    m.doseAmt = amt
                    m.times = ts
                    m.stock = st
                    m.photo = pendingPhoto
                    if (!same) {
                        m.takenDay = ""
                        m.takenMask = 0
                    }
                    Store.save(this, all)
                    Scheduler.scheduleMed(this, m)
                }
            }
            d.dismiss()
            reload()
        }
        if (edit != null) {
            d.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
                d.dismiss()
                confirmDelete(edit)
            }
        }
    }

    private fun confirmDelete(m: Med) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_title)
            .setMessage(m.name)
            .setPositiveButton(R.string.delete) { _, _ ->
                Scheduler.cancelMed(this, m.id)
                val nm = NotificationManagerCompat.from(this)
                for (s in 0..9) nm.cancel(Scheduler.code(m.id, s))
                nm.cancel(9000000 + m.id)
                val all = Store.load(this)
                all.removeAll { it.id == m.id }
                Store.save(this, all)
                reload()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askBought(m: Med) {
        val et = EditText(this)
        et.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        et.textSize = 22f
        val pad = Ui.dp(this, 24)
        et.setPadding(pad, pad, pad, pad)
        AlertDialog.Builder(this)
            .setTitle(R.string.bought_title)
            .setView(et)
            .setPositiveButton(R.string.save) { _, _ ->
                val n = Store.parseNum(et.text.toString())
                if (n != null && n > 0) {
                    val all = Store.load(this)
                    val x = all.firstOrNull { it.id == m.id }
                    if (x != null) {
                        x.stock = x.stock + n
                        Store.save(this, all)
                    }
                    NotificationManagerCompat.from(this).cancel(9000000 + m.id)
                    reload()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun bindSlot(h: SlotVH, s: Slot) {
        val m = s.med
        val taken = Store.isTaken(m, s.idx)
        val low = Store.isLow(m)
        h.name.text = m.name
        h.info.text = m.doseLabel + "  •  " + Store.fmt(s.minute)
        h.stock.text = getString(R.string.stock_have, Store.fmtNum(m.stock))
        h.card.strokeColor = if (taken) Ui.BD else Ui.PRIMARY
        h.card.strokeWidth = Ui.dp(this, if (taken) 1 else 2)

        val bmp = if (m.photo.isNotEmpty()) Ui.decode(m.photo, 160) else null
        if (bmp != null) {
            h.photo.setImageBitmap(bmp)
            h.photo.visibility = View.VISIBLE
        } else {
            h.photo.visibility = View.GONE
        }

        h.done.visibility = if (taken) View.VISIBLE else View.GONE
        h.warn.visibility = if (low) View.VISIBLE else View.GONE
        h.warn.text = getString(R.string.low_warn, Store.fmtNum(m.stock))
        h.take.visibility = if (taken) View.GONE else View.VISIBLE
        h.snooze.visibility = if (taken) View.GONE else View.VISIBLE
        h.buy.visibility = if (low) View.VISIBLE else View.GONE
        h.row2.visibility = if (!taken || low) View.VISIBLE else View.GONE

        h.take.setOnClickListener {
            val r = Store.take(this, m.id, s.idx)
            if (r != null) Notif.checkLow(this, r.first, r.second)
            NotificationManagerCompat.from(this).cancel(Scheduler.code(m.id, s.idx))
            reload()
        }
        h.snooze.setOnClickListener {
            Scheduler.followUp(this, m.id, s.idx, 1, 10)
            toast(R.string.snoozed)
        }
        h.buy.setOnClickListener { askBought(m) }
        h.itemView.setOnClickListener { showEditor(m) }
    }

    inner class RowAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemViewType(position: Int): Int = if (rows[position] is String) 0 else 1

        override fun getItemCount(): Int = rows.size

        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
            if (t == 0) {
                val tv = TextView(p.context)
                tv.layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                tv.textSize = 17f
                tv.setTextColor(Ui.TX2)
                tv.setPadding(Ui.dp(p.context, 6), Ui.dp(p.context, 10), 0, Ui.dp(p.context, 2))
                return object : RecyclerView.ViewHolder(tv) {}
            }
            return SlotVH(LayoutInflater.from(p.context).inflate(R.layout.item_slot, p, false))
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
            if (h is SlotVH) {
                bindSlot(h, rows[i] as Slot)
            } else {
                (h.itemView as TextView).text = rows[i] as String
            }
        }
    }
}

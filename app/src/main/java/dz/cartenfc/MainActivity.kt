package dz.cartenfc

import android.app.Activity
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Bundle
import android.provider.ContactsContract
import android.text.InputType
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private lateinit var etName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etEmail: EditText
    private lateinit var etOrg: EditText
    private lateinit var status: TextView
    private var nfc: NfcAdapter? = null

    private fun field(hint: String, type: Int = InputType.TYPE_CLASS_TEXT) =
        EditText(this).apply { this.hint = hint; inputType = type }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfc = NfcAdapter.getDefaultAdapter(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }
        etName = field("Nom complet")
        etPhone = field("Téléphone", InputType.TYPE_CLASS_PHONE)
        etEmail = field("E-mail", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        etOrg = field("Société / Poste")
        status = TextView(this).apply { setPadding(0, 30, 0, 0) }

        val btnSave = Button(this).apply {
            text = "Enregistrer et activer le partage NFC"
            setOnClickListener { save() }
        }
        val btnWrite = Button(this).apply {
            text = "Écrire sur une puce NFC (NTAG)"
            setOnClickListener { startWrite() }
        }
        val info = TextView(this).apply {
            text = "Partage : après l'enregistrement, écran allumé et déverrouillé, " +
                "approchez le dos des deux téléphones."
            setPadding(0, 30, 0, 0)
        }
        listOf(etName, etPhone, etEmail, etOrg, btnSave, btnWrite, info, status).forEach { col.addView(it) }
        setContentView(ScrollView(this).apply { addView(col) })

        val p = getSharedPreferences("card", MODE_PRIVATE)
        etName.setText(p.getString("name", ""))
        etPhone.setText(p.getString("phone", ""))
        etEmail.setText(p.getString("email", ""))
        etOrg.setText(p.getString("org", ""))

        if (nfc == null) status.text = "NFC non disponible sur cet appareil."
        else if (nfc?.isEnabled == false) status.text = "Activez le NFC dans les paramètres."

        handleIntent(intent)
    }

    private fun save(): String {
        val vcard = VCard.build(
            etName.text.toString(), etPhone.text.toString(),
            etEmail.text.toString(), etOrg.text.toString()
        )
        getSharedPreferences("card", MODE_PRIVATE).edit()
            .putString("name", etName.text.toString())
            .putString("phone", etPhone.text.toString())
            .putString("email", etEmail.text.toString())
            .putString("org", etOrg.text.toString())
            .putString("vcard", vcard).apply()
        status.text = "Carte enregistrée. Prête à être partagée."
        return vcard
    }

    // ---- Écriture sur puce ----
    private fun startWrite() {
        val vcard = save()
        val adapter = nfc ?: return
        status.text = "Approchez une puce NFC vierge…"
        adapter.enableReaderMode(this, { tag -> writeTag(tag, vcard) },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
    }

    private fun writeTag(tag: Tag, vcard: String) {
        val msg = NdefMessage(NdefRecord.createMime("text/vcard", vcard.toByteArray(Charsets.UTF_8)))
        val result = try {
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                when {
                    !ndef.isWritable -> "Puce en lecture seule."
                    ndef.maxSize < msg.byteArrayLength -> "Puce trop petite."
                    else -> { ndef.writeNdefMessage(msg); "Carte écrite sur la puce ✔" }
                }.also { ndef.close() }
            } else {
                val f = NdefFormatable.get(tag)
                if (f != null) { f.connect(); f.format(msg); f.close(); "Puce formatée et écrite ✔" }
                else "Puce non compatible."
            }
        } catch (e: Exception) { "Erreur : ${e.message}" }
        runOnUiThread {
            status.text = result
            nfc?.disableReaderMode(this)
        }
    }

    // ---- Réception d'une carte ----
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return
        val raw = i.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES) ?: return
        val rec = (raw[0] as NdefMessage).records.firstOrNull() ?: return
        val (name, phone, mail, org) = VCard.parse(String(rec.payload, Charsets.UTF_8))
        startActivity(Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.NAME, name)
            putExtra(ContactsContract.Intents.Insert.PHONE, phone)
            putExtra(ContactsContract.Intents.Insert.EMAIL, mail)
            putExtra(ContactsContract.Intents.Insert.COMPANY, org)
        })
    }

    override fun onPause() {
        super.onPause()
        nfc?.disableReaderMode(this)
    }
}

package org.bitcoinfaucet.wallet

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class MainActivity : Activity() {
    companion object {
        init { System.loadLibrary("btcF_wallet") }
        private const val DEVELOPMENT_ADDRESS_VERSION = 0x42
        private const val DEVELOPMENT_WIF_VERSION = 0x42
    }

    private external fun nativeCreateWallet(path: String, passphrase: ByteArray, version: Int): String?
    private external fun nativeGetAddress(path: String, passphrase: ByteArray, version: Int): String?
    private external fun nativeChangePassphrase(path: String, oldPassphrase: ByteArray, newPassphrase: ByteArray): Boolean
    private external fun nativeImportWif(wif: String, path: String, passphrase: ByteArray, wifVersion: Int, addressVersion: Int): String?
    private external fun nativeExportWif(path: String, passphrase: ByteArray, version: Int): String?

    private external fun nativeWalletPublicKey(encoded: ByteArray): ByteArray?

    // Development address format: Bech32m, version 1, SHA-256 of raw ML-DSA-65 public key.
    private fun pqAddress(publicKey: ByteArray): String {
        require(publicKey.size == 1952)
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(publicKey)
        val data = mutableListOf(1)
        var acc = 0
        var bits = 0
        for (b in digest) {
            acc = ((acc shl 8) or (b.toInt() and 255)) and 4095
            bits += 8
            while (bits >= 5) {
                bits -= 5
                data.add((acc shr bits) and 31)
            }
        }
        if (bits > 0) data.add((acc shl (5 - bits)) and 31)
        val hrp = "btcn"
        var chk = 1
        val generators = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        for (v in hrp.map { it.code shr 5 } + listOf(0) + hrp.map { it.code and 31 } + data + List(6) { 0 }) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0..4) if (((top ushr i) and 1) != 0) chk = chk xor generators[i]
        }
        chk = chk xor 0x2bc830a3
        val alphabet = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
        return hrp + "1" + (data + (0..5).map { (chk ushr (5 * (5 - it))) and 31 }).map { alphabet[it] }.joinToString("")
    }

    private var showHome: () -> Unit = {}
    private lateinit var connectionView: TextView
    private var stopConnectionObserver: (() -> Unit)? = null

    override fun onStart() {
        super.onStart()
        stopConnectionObserver = FirebaseTransport.observeConnection(this) { connected, detail ->
            connectionView.text = if (connected) "●  Network Connected" else "●  Network Waiting"
            connectionView.setTextColor(if (connected) 0xff69db9c.toInt() else 0xffff8585.toInt())
        }
    }

    override fun onStop() {
        stopConnectionObserver?.invoke()
        stopConnectionObserver = null
        super.onStop()
    }

    private lateinit var status: TextView
    private lateinit var addressView: TextView
    private lateinit var passphrase: EditText
    private lateinit var confirmation: EditText
    private lateinit var newPassphrase: EditText
    private lateinit var oldPassphrase: EditText
    private lateinit var wifInput: EditText

    private val walletFile: File by lazy { File(noBackupFilesDir, "btcf-wallet-v1.dat") }
    private val backupTempFile: File by lazy { File(cacheDir, "btcf-wallet-import.tmp") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        status.text = "Welcome to Bitcoin Network."
    }

    private fun passwordField(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        isSingleLine = true
    }

    private val gold = 0xffe8b94f.toInt()
    private val dark = 0xff100f1d.toInt()
    private val muted = 0xffb5bac4.toInt()
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun panelColor(color: Int, radius: Int = 20) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun label(value: String, size: Float = 16f, color: Int = -1) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            setPadding(0, dp(5), 0, dp(5))
        }

    private fun action(parent: LinearLayout, name: String, run: () -> Unit) {
        parent.addView(Button(this).apply {
            text = name
            isAllCaps = false
            setTextColor(dark)
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xffffdf8b.toInt(), 0xffd5a642.toInt())).apply { cornerRadius = dp(16).toFloat() }
            setOnClickListener { run() }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
    }

    private fun section(parent: LinearLayout, title: String): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelColor(0xff1b1930.toInt()).apply { setStroke(dp(1), 0xff49415e.toInt()) }
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        parent.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        panel.addView(label(title, 19f, gold))
        return panel
    }

    private fun buildScreen() {
        window.statusBarColor = dark
        window.navigationBarColor = dark
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(dark)
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(12))
        }
        val coin = TextView(this).apply {
            text = "BC"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(0xff2b210c.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xffffe8a6.toInt(), 0xffb9872c.toInt())
            ).apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setStroke(dp(2), 0xfff4d37c.toInt()) }
        }
        header.addView(coin, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(label("BTCN", 25f, gold).apply { setTypeface(null, android.graphics.Typeface.BOLD); letterSpacing = 0.12f })
        brand.addView(label("BITCOIN NETWORK", 10f, muted).apply { letterSpacing = 0.16f })
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        connectionView = label("●  Network Waiting", 12f, muted).apply {
            background = panelColor(0xff211f34.toInt(), 18).apply { setStroke(dp(1), 0xff49415e.toInt()) }
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        header.addView(connectionView)
        root.addView(header)
        status = label("", 13f, muted).apply {
            background = panelColor(0xff1b1930.toInt(), 12)
            setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        root.addView(status)

        val pages = android.widget.FrameLayout(this)
        root.addView(pages, LinearLayout.LayoutParams(-1, 0, 1f))
        val navigation = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(navigation, LinearLayout.LayoutParams(-1, dp(60)))
        val screens = mutableListOf<ScrollView>()
        fun page(): LinearLayout {
            val scroll = ScrollView(this).apply { isFillViewport = true }
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12), 0, dp(12))
            }
            scroll.addView(body)
            pages.addView(scroll, android.widget.FrameLayout.LayoutParams(-1, -1))
            screens.add(scroll)
            return body
        }

        val home = page()
        val overview = section(home, "Your BTCN wallet")
        overview.addView(label("TOTAL BALANCE", 11f, muted).apply { letterSpacing = 0.12f })
        val balanceView = label("— BTCN", 34f, gold).apply { setTypeface(null, android.graphics.Typeface.BOLD) }
        overview.addView(balanceView)
        val homeAddress = label("Open your wallet to display your btcn1 address.", 13f, muted).apply { setTextIsSelectable(true) }
        overview.addView(homeAddress)
        overview.addView(label("Balance will appear after the verified ledger is online.", 12f, muted))
        val networkPanel = section(home, "Network status")
        networkPanel.addView(label("Automatic network connection", 16f))
        networkPanel.addView(label("Bitcoin Network Testnet • No Mainnet funds", 13f, muted))
        val securityPanel = section(home, "Post-quantum security")
        securityPanel.addView(label("ML-DSA-65 wallet signatures", 16f))
        securityPanel.addView(label("Private keys are generated locally and are never uploaded.", 13f, muted))
        val quick = section(home, "Getting started")
        quick.addView(label("1. Generate your ML-DSA-65 private key.\n2. Back it up offline.\n3. Open your wallet to derive your btcn1 address.", 14f, muted))

        val mining = page()
        val miningHero = section(mining, "⛏  BTCN Miner")
        miningHero.addView(label("Phone participation", 22f, gold).apply { setTypeface(null, android.graphics.Typeface.BOLD) })
        miningHero.addView(label("Your phone proves its presence through signed ML-DSA-65 heartbeats. No mining hardware is required.", 14f, muted))
        val miningStats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun statCell(value: String, caption: String): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = panelColor(0xff141326.toInt(), 14).apply { setStroke(dp(1), 0xff49415e.toInt()) }
                setPadding(dp(8), dp(12), dp(8), dp(12))
                addView(label(value, 19f, gold).apply { setTypeface(null, android.graphics.Typeface.BOLD); gravity = Gravity.CENTER })
                addView(label(caption, 11f, muted).apply { gravity = Gravity.CENTER })
            }
        }
        miningStats.addView(statCell("—", "Epoch"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        miningStats.addView(statCell("—", "Miners present"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        miningStats.addView(statCell("—", "Your reward"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        miningHero.addView(miningStats)
        val participation = section(mining, "Participation status")
        participation.addView(label("Awaiting verified node admission", 17f, gold))
        participation.addView(label("The app can submit signed presence claims. Mining rewards, live miner counts and the 50 BTCN / 10-minute distribution remain disabled until consensus and the public ledger are implemented and audited.", 13f, muted))
        action(participation, "Start participation") { startParticipationService() }
        action(participation, "Stop participation") { stopParticipationService() }
        section(mining, "Fair distribution").addView(label("Planned emission: 50 BTCN per 10-minute epoch, shared equally among verified eligible participants. No rewards are currently issued.", 13f, muted))

        val wallet = page()
        val pqWallet = section(wallet, "ML-DSA-65 Wallet")
        pqWallet.addView(label("Development keys only. Transactions are not enabled.", 14f, muted))
        val privateKey = passwordField("Enter private key").apply {
            setTextColor(-1)
            setHintTextColor(muted)
            isSaveEnabled = false
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
        }
        pqWallet.addView(privateKey)
        action(pqWallet, "Reveal private key for offline backup") {
            if (privateKey.text.isEmpty()) {
                status.text = "Generate or enter a private key first."
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Private key backup")
                    .setMessage("Anyone with this key controls the wallet. Save it offline. Never send it to a server.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Reveal") { _, _ ->
                        val backup = TextView(this).apply {
                            text = privateKey.text.toString()
                            setTextIsSelectable(true)
                            setPadding(dp(16), dp(12), dp(16), dp(12))
                        }
                        val scroll = ScrollView(this).apply { addView(backup) }
                        val dialog = AlertDialog.Builder(this).setTitle("ML-DSA-65 private key")
                            .setView(scroll).setPositiveButton("Close", null).create()
                        dialog.setOnDismissListener { backup.text = "" }
                        dialog.show()
                    }.show()
            }
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        action(pqWallet, "Generate Private Key 🔑") {
            val keys = ParticipationService().generateIndependentWalletKey()
            if (keys == null || keys.size != 2 || keys[1].size != 1952) {
                keys?.forEach { it.fill(0) }
                status.text = "ML-DSA-65 key generation failed."
            } else {
                try {
                    privateKey.setText(android.util.Base64.encodeToString(keys[0], android.util.Base64.NO_WRAP))
                    status.text = "Private key generated locally. Save it securely offline."
                } finally {
                    keys.forEach { it.fill(0) }
                }
            }
        }
        val pqAddressView = label("", 14f).apply { setTextIsSelectable(true) }
        pqWallet.addView(pqAddressView)
        action(pqWallet, "Open Wallet") {
            pqAddressView.text = ""
            var key: ByteArray? = null
            try {
                key = android.util.Base64.decode(privateKey.text.toString(), android.util.Base64.NO_WRAP)
                val challenge = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
                val signature = ParticipationService().signWalletChallenge(key, challenge)
                status.text = if (signature != null && signature.size == 3309) {
                    signature.fill(0)
                    val publicKey = nativeWalletPublicKey(key)
                        ?: throw IllegalArgumentException("Invalid ML-DSA key")
                    val address = pqAddress(publicKey)
                    pqAddressView.text = address
                    homeAddress.text = address
                    balanceView.text = "— BTCN"
                    showHome()
                    "Wallet address opened. Ledger balance unavailable."
                } else "Invalid ML-DSA-65 private key."
            } catch (_: Exception) {
                status.text = "Invalid private key encoding."
            } finally {
                key?.fill(0)
                if (pqAddressView.text.isNotEmpty()) privateKey.text.clear()
            }
        }
        val settings = page()
        val legacy = section(settings, "Development wallet recovery")
        legacy.addView(label("Legacy keys only. Not a BTCN Mainnet wallet.", 14f, muted))
        passphrase = passwordField("Wallet passphrase")
        confirmation = passwordField("Confirm passphrase")
        wifInput = passwordField("Legacy WIF")
        for (field in listOf(passphrase, confirmation, wifInput)) {
            field.setTextColor(-1)
            field.setHintTextColor(muted)
            legacy.addView(field)
        }
        action(legacy, "Unlock legacy wallet") { unlockWallet() }
        action(legacy, "Export encrypted backup") { exportBackup() }
        action(legacy, "Import encrypted backup") { importBackup() }
        action(legacy, "Export legacy private key") { exportWif() }
        addressView = label("", 14f).apply { setTextIsSelectable(true) }
        legacy.addView(addressView)

        val security = section(settings, "Security")
        oldPassphrase = passwordField("Current passphrase")
        newPassphrase = passwordField("New passphrase")
        for (field in listOf(oldPassphrase, newPassphrase)) {
            field.setTextColor(-1)
            field.setHintTextColor(muted)
            security.addView(field)
        }
        action(security, "Change legacy passphrase") { changePassphrase() }
        section(settings, "About").addView(label("Bitcoin Network • Development build", 15f, muted))

        val tabs = mutableListOf<TextView>()
        fun select(index: Int) {
            screens.forEachIndexed { i, screen ->
                screen.visibility = if (i == index) android.view.View.VISIBLE else android.view.View.GONE
            }
            tabs.forEachIndexed { i, tab -> tab.apply { setTextColor(if (i == index) gold else muted); background = panelColor(if (i == index) 0xff303039.toInt() else dark, 12) } }
        }
        listOf("Home", "Miner", "Wallet", "Settings").forEachIndexed { index, name ->
            val tab = label(listOf("⌂", "⛏", "◉", "⚙")[index] + "\n" + name, 12f).apply {
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener { select(index) }
            }
            tabs.add(tab)
            navigation.addView(tab, LinearLayout.LayoutParams(0, -1, 1f))
        }
        showHome = { select(0) }
        select(0)
        setContentView(root)
    }

    private fun startParticipationService() {
        val intent = Intent(this, ParticipationService::class.java).setAction(ParticipationService.ACTION_START)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            status.text = "Participation service requested. Check network status."
        } catch (error: Exception) {
            status.text = "Unable to start participation service: " + (error.message ?: "unknown error")
        }
    }

    private fun stopParticipationService() {
        getSharedPreferences("btcn_participation_v1", MODE_PRIVATE)
            .edit().putBoolean("enabled", false).apply()
        stopService(Intent(this, ParticipationService::class.java))
        status.text = "Participation service stop requested."
    }

    private fun consume(edit: EditText): ByteArray {
        val value = edit.text.toString().toByteArray(Charsets.UTF_8)
        edit.text?.clear()
        return value
    }

    private fun clearAllInputs() {
        passphrase.text?.clear()
        confirmation.text?.clear()
        oldPassphrase.text?.clear()
        newPassphrase.text?.clear()
        wifInput.text?.clear()
    }

    private fun createWallet() {
        val first = consume(passphrase)
        val second = consume(confirmation)
        try {
            if (first.size < 12 || !first.contentEquals(second)) {
                status.text = "Passphrases must match and contain at least 12 characters."
                return
            }
            if (walletFile.exists()) {
                status.text = "A wallet file already exists. Unlock it or back it up before replacing anything."
                return
            }
            val address = nativeCreateWallet(walletFile.absolutePath, first, DEVELOPMENT_ADDRESS_VERSION)
            if (address == null) {
                status.text = "Wallet creation failed. No wallet was confirmed."
                addressView.text = ""
            } else {
                status.text = "Encrypted wallet created locally. This is a development-only address."
                addressView.text = address
            }
        } finally {
            first.fill(0)
            second.fill(0)
            clearAllInputs()
        }
    }

    private fun unlockWallet() {
        val secret = consume(passphrase)
        try {
            if (secret.size < 12) {
                status.text = "Enter the wallet passphrase (at least 12 characters)."
                return
            }
            val target = if (pendingRestore) backupTempFile else walletFile
            val address = nativeGetAddress(target.absolutePath, secret, DEVELOPMENT_ADDRESS_VERSION)
            if (address == null) {
                status.text = "Unable to unlock wallet. Check the passphrase and wallet file."
                addressView.text = ""
            } else {
                if (pendingRestore) {
                    if (!backupTempFile.renameTo(walletFile)) {
                        status.text = "Backup validated, but final import failed. The temporary file remains in app cache."
                        return
                    }
                    pendingRestore = false
                }
                status.text = "Wallet unlocked. The address below is development-only."
                addressView.text = address
            }
        } finally {
            secret.fill(0)
            clearAllInputs()
        }
    }

    private fun importWif() {
        val wif = wifInput.text.toString().trim()
        wifInput.text?.clear()
        val first = consume(passphrase)
        val second = consume(confirmation)
        try {
            if (walletFile.exists()) {
                status.text = "A wallet already exists. Back it up before importing another key."
                return
            }
            if (wif.isBlank() || first.size < 12 || !first.contentEquals(second)) {
                status.text = "Enter a valid development WIF and matching passphrases of at least 12 characters."
                return
            }
            val address = nativeImportWif(wif, walletFile.absolutePath, first,
                DEVELOPMENT_WIF_VERSION, DEVELOPMENT_ADDRESS_VERSION)
            if (address == null) {
                status.text = "WIF import failed. Check its format and development version."
            } else {
                status.text = "WIF imported and encrypted locally. The address is development-only."
                addressView.text = address
            }
        } finally {
            first.fill(0)
            second.fill(0)
            clearAllInputs()
        }
    }

    private fun exportWif() {
        val secret = consume(passphrase)
        try {
            if (secret.size < 12) {
                status.text = "Enter the wallet passphrase first."
                return
            }
            val wif = nativeExportWif(walletFile.absolutePath, secret, DEVELOPMENT_WIF_VERSION)
            if (wif == null) {
                status.text = "Unable to unlock wallet or export WIF."
                return
            }
            AlertDialog.Builder(this)
                .setTitle("Sensitive private key")
                .setMessage("This WIF gives full control of the wallet. Anyone who sees or copies it can spend its funds. The 0x42 prefix is development-only, not an official BTC WIF prefix. Continue?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reveal WIF") { _, _ -> showWif(wif) }
                .show()
        } finally {
            secret.fill(0)
            clearAllInputs()
        }
    }

    private fun showWif(wif: String) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 12, 32, 8)
        }
        panel.addView(TextView(this).apply {
            text = "Keep this private key offline. Do not send it to anyone."
            textSize = 14f
        })
        panel.addView(TextView(this).apply {
            text = wif
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(0, 12, 0, 12)
        })
        AlertDialog.Builder(this)
            .setTitle("Development WIF")
            .setView(panel)
            .setPositiveButton("Copy WIF") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("BTC development WIF", wif))
                status.text = "WIF copied. Clear your clipboard after securely saving it."
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun exportBackup() {
        if (!walletFile.exists()) {
            status.text = "Create or import a wallet before exporting a backup."
            return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, "btcf-wallet-encrypted-backup.dat")
        }
        startActivityForResult(intent, 4101)
    }

    private fun importBackup() {
        if (walletFile.exists()) {
            status.text = "A wallet already exists. Export its backup and move it safely before restoring another wallet."
            return
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
        }
        startActivityForResult(intent, 4102)
    }

    private var pendingRestore = false

    @Deprecated("Uses the platform document picker for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri: Uri = data.data!!
        try {
            when (requestCode) {
                4101 -> {
                    contentResolver.openOutputStream(uri, "w")?.use { output ->
                        FileInputStream(walletFile).use { input -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Unable to open backup destination")
                    status.text = "Encrypted wallet backup exported. Keep it and the passphrase separately."
                }
                4102 -> {
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(backupTempFile, false).use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Unable to open selected backup")
                    if (backupTempFile.length() != 81L) {
                        backupTempFile.delete()
                        throw IllegalArgumentException("Unsupported wallet backup size")
                    }
                    pendingRestore = true
                    status.text = "Backup copied temporarily. Enter its passphrase above, then tap Unlock wallet to validate and import it."
                }
            }
        } catch (error: Exception) {
            status.text = "Backup operation failed: " + (error.message ?: "unknown error")
        }
    }

    private fun changePassphrase() {
        val old = consume(oldPassphrase)
        val fresh = consume(newPassphrase)
        try {
            if (old.size < 12 || fresh.size < 12) {
                status.text = "Both passphrases must contain at least 12 characters."
                return
            }
            status.text = if (nativeChangePassphrase(walletFile.absolutePath, old, fresh)) {
                "Wallet passphrase changed successfully."
            } else {
                "Passphrase change failed. The previous wallet file should remain intact."
            }
        } finally {
            old.fill(0)
            fresh.fill(0)
            clearAllInputs()
        }
    }
}

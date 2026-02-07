package com.android.settings.notification.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.AtomicFile
import android.util.Xml
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.core.SubSettingLauncher
import com.android.settingslib.widget.SelectorWithWidgetPreference
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.time.LocalDate

/**
 * Data model for a vibration pattern.
 */
data class VibrationPattern(
    val id: String,
    var name: String,
    val pattern: LongArray,
    var isSelected: Boolean = false,
    var isPlaying: Boolean = false,
    val viewType: Int = TYPE_NORMAL
) {
    companion object {
        const val TYPE_NORMAL = 0
        const val TYPE_ADD_NEW = 1
    }
}

/**
 * A fragment that allows users to select, preview, and manage vibration patterns.
 * Follows the AOSP Settings design language by using the Preference framework.
 */
class VibrationPatternSelectFragment : SettingsPreferenceFragment() {

    private lateinit var mVibrator: Vibrator
    private val mPatterns = mutableListOf<VibrationPattern>()
    private val mHandler = Handler(Looper.getMainLooper())
    private val CODE_RECORD = 1002
    private val CODE_WRITE = 1003

    override fun getMetricsCategory(): Int = 0

    // Returning 0 because we construct the PreferenceScreen dynamically in code
    override fun getPreferenceScreenResId(): Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mVibrator = requireContext().getSystemService(Vibrator::class.java)
        setHasOptionsMenu(true)

        // Listener for renaming custom patterns via DialogFragment
        parentFragmentManager.setFragmentResultListener("rename_request", this) { _, bundle ->
            val id = bundle.getString("id")
            val newName = bundle.getString("new_name")
            mPatterns.find { it.id == id }?.let {
                it.name = newName ?: ""
                savePatternsToXml(requireContext(), mPatterns)
                updatePreferenceList()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mHandler.removeCallbacksAndMessages(null)
        mVibrator.cancel()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val currentPattern = arguments?.getLongArray(VibrationPatternUtils.EXTRA_VIBRATION_PATTERN) ?: LongArray(0)
        
        mPatterns.clear()
        mPatterns.addAll(getVibrationPatterns(currentPattern))
        updatePreferenceList()
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        val menuItem = menu.add(Menu.NONE, Menu.FIRST, Menu.NONE, R.string.done)
        menuItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == Menu.FIRST) {
            saveAndExit()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun saveAndExit() {
        val selected = mPatterns.find { it.isSelected } ?: return
        val result = Bundle().apply {
            putLongArray(VibrationPatternUtils.EXTRA_VIBRATION_PATTERN, selected.pattern)
        }
        mVibrator.cancel()
        requireActivity().setResult(Activity.RESULT_OK, Intent().putExtras(result))
        requireActivity().finish()
    }

    private fun updatePreferenceList() {
        val screen = preferenceScreen ?: preferenceManager.createPreferenceScreen(requireContext())
        preferenceScreen = screen
        screen.removeAll()

        mPatterns.filter { it.viewType == VibrationPattern.TYPE_NORMAL }.forEach { pattern ->
            val pref = SelectorWithWidgetPreference(requireContext())
            pref.key = pattern.id
            pref.title = pattern.name
            pref.isChecked = pattern.isSelected

            pref.setIcon(if (pattern.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)

            pref.setOnClickListener {
                mPatterns.forEach { 
                    it.isSelected = (it.id == pattern.id) 
                }
                updatePreferenceList()
            }

            pref.setOnPreferenceClickListener {
                onPlayToggle(pattern)
                true 
            }

            if (pattern.id != "default") {
                pref.setExtraWidgetOnClickListener { onMoreOptions(pattern) }
            }
            screen.addPreference(pref)
        }

        screen.addPreference(createActionPreference("Record new pattern", CODE_RECORD))
        screen.addPreference(createActionPreference("Write new pattern", CODE_WRITE))
    }

    private fun createActionPreference(titleStr: String, requestCode: Int): Preference {
        return Preference(requireContext()).apply {
            title = titleStr
            setIcon(R.drawable.ic_add_24dp)
            setOnPreferenceClickListener {
                if (requestCode == CODE_RECORD) onRecordNewPattern() else onWriteNewPattern()
                true
            }
        }
    }

    private fun onPlayToggle(pattern: VibrationPattern) {
        val wasPlaying = pattern.isPlaying
        
        // Always stop existing vibrations and clear scheduled resets
        mVibrator.cancel()
        mHandler.removeCallbacksAndMessages(null)
        mPatterns.forEach { it.isPlaying = false }

        if (!wasPlaying) {
            val patArr = if (pattern.pattern.isEmpty()) {
                VibrationPatternUtils.getDefaultPattern(requireContext())
            } else {
                pattern.pattern
            }
            
            mVibrator.vibrate(VibrationEffect.createWaveform(patArr, -1))
            pattern.isPlaying = true
            
            // Calculate total duration to reset the icon
            val totalDuration = patArr.sum()
            if (totalDuration > 0) {
                mHandler.postDelayed({
                    pattern.isPlaying = false
                    updatePreferenceList()
                }, totalDuration)
            }
        }
        updatePreferenceList()
    }

    private fun onMoreOptions(pattern: VibrationPattern) {
        val options = arrayOf("Rename", "Delete")
        AlertDialog.Builder(requireContext())
            .setTitle("Options for ${pattern.name}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> promptUserRenamePattern(pattern)
                    1 -> {
                        mPatterns.remove(pattern)
                        savePatternsToXml(requireContext(), mPatterns)
                        updatePreferenceList()
                    }
                }
            }
            .show()
    }

    private fun onRecordNewPattern() {
        SubSettingLauncher(requireContext())
            .setDestination(VibrationPatternRecorderFragment::class.java.name)
            .setTitleText("Record Vibration Pattern")
            .setSourceMetricsCategory(getMetricsCategory())
            .setResultListener(this, CODE_RECORD)
            .launch()
    }

    private fun onWriteNewPattern() {
        // Implement when VibrationPatternWriterFragment is ready
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == Activity.RESULT_OK && data != null) {
            data.getLongArrayExtra(VibrationPatternUtils.EXTRA_VIBRATION_PATTERN)?.let { newArr ->
                val newPattern = VibrationPattern(
                    id = "custom_${System.currentTimeMillis()}",
                    name = "Custom Pattern",
                    pattern = newArr,
                    isSelected = true
                )
                mPatterns.forEach { it.isSelected = false }
                mPatterns.add(newPattern)
                savePatternsToXml(requireContext(), mPatterns)
                updatePreferenceList()
            }
        }
    }

    private fun promptUserRenamePattern(pattern: VibrationPattern) {
        val dialog = RenameDialog.newInstance(pattern.id)
        dialog.show(parentFragmentManager, "RenameDialog")
    }

    private fun getVibrationPatterns(currentPattern: LongArray): MutableList<VibrationPattern> {
        val patterns = loadFromXml(requireContext())
        patterns.add(0, VibrationPattern("default", "Default", LongArray(0)))
        
        var found = false
        patterns.forEach { p ->
            if (p.pattern.contentEquals(currentPattern)) {
                p.isSelected = true
                found = true
            }
        }
        
        if (!found && currentPattern.isNotEmpty()) {
            val custom = VibrationPattern(
                "custom_${System.currentTimeMillis()}", 
                "Pattern ${LocalDate.now()}", 
                currentPattern, 
                isSelected = true
            )
            patterns.add(custom)
            savePatternsToXml(requireContext(), patterns)
        } else if (!found) {
            patterns[0].isSelected = true
        }
        return patterns
    }

    private fun loadFromXml(context: Context): MutableList<VibrationPattern> {
        val file = File(context.filesDir, "vibration_patterns.xml")
        if (!file.exists()) return mutableListOf()
        val patterns = mutableListOf<VibrationPattern>()
        try {
            file.inputStream().use { inputStream ->
                val parser = Xml.newPullParser()
                parser.setInput(inputStream, "UTF-8")
                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG && parser.name == "pattern") {
                        val id = parser.getAttributeValue(null, "id")
                        val name = parser.getAttributeValue(null, "name")
                        val pStr = parser.getAttributeValue(null, "pattern")
                        val pArr = pStr.split(",").filter { it.isNotEmpty() }.map { it.toLong() }.toLongArray()
                        patterns.add(VibrationPattern(id, name, pArr))
                    }
                    eventType = parser.next()
                }
            }
        } catch (e: Exception) { e.printStackTrace() }
        return patterns
    }

    private fun savePatternsToXml(context: Context, patterns: List<VibrationPattern>) {
        val file = File(context.filesDir, "vibration_patterns.xml")
        val atomicFile = AtomicFile(file)
        val fos = atomicFile.startWrite()
        try {
            val serializer = Xml.newSerializer()
            serializer.setOutput(fos, "UTF-8")
            serializer.startDocument("UTF-8", true)
            serializer.startTag(null, "patterns")
            for (p in patterns) {
                if (p.id == "default") continue
                serializer.startTag(null, "pattern")
                serializer.attribute(null, "id", p.id)
                serializer.attribute(null, "name", p.name)
                serializer.attribute(null, "pattern", p.pattern.joinToString(","))
                serializer.endTag(null, "pattern")
            }
            serializer.endTag(null, "patterns")
            serializer.endDocument()
            atomicFile.finishWrite(fos)
        } catch (e: Exception) { atomicFile.failWrite(fos) }
    }

    class RenameDialog : DialogFragment() {
        companion object {
            fun newInstance(id: String) = RenameDialog().apply { 
                arguments = Bundle().apply { putString("id", id) } 
            }
        }
        override fun onCreateDialog(savedInstanceState: Bundle?): android.app.Dialog {
            val input = EditText(requireContext())
            return AlertDialog.Builder(requireContext())
                .setTitle("Rename Pattern")
                .setView(input)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    val res = Bundle().apply { 
                        putString("new_name", input.text.toString())
                        putString("id", requireArguments().getString("id"))
                    }
                    parentFragmentManager.setFragmentResult("rename_request", res)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .create()
        }
    }
}
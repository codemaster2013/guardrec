package com.darshil.guardrec

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecorderFragment : Fragment() {

    private lateinit var statusText: TextView
    private lateinit var recordButton: Button
    private lateinit var audioCheck: CheckBox
    private lateinit var emptyText: TextView
    private lateinit var adapter: RecordingsAdapter

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
                val intent = Intent(requireContext(), ScreenRecorderService::class.java).apply {
                    action = ScreenRecorderService.ACTION_START
                    putExtra(ScreenRecorderService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenRecorderService.EXTRA_RESULT_DATA, data)
                }
                ContextCompat.startForegroundService(requireContext(), intent)
            } else {
                Toast.makeText(requireContext(), R.string.permission_denied, Toast.LENGTH_SHORT).show()
            }
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchProjection()
            } else {
                Toast.makeText(requireContext(), R.string.audio_permission_denied, Toast.LENGTH_SHORT).show()
                Prefs.setRecordAudio(requireContext(), false)
                audioCheck.isChecked = false
                launchProjection()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_recorder, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        statusText = view.findViewById(R.id.recorderStatus)
        recordButton = view.findViewById(R.id.recordButton)
        audioCheck = view.findViewById(R.id.audioCheck)
        emptyText = view.findViewById(R.id.recordingsEmpty)

        audioCheck.isChecked = Prefs.getRecordAudio(requireContext())
        audioCheck.setOnCheckedChangeListener { _, checked ->
            Prefs.setRecordAudio(requireContext(), checked)
        }

        val qualitySpinner = view.findViewById<android.widget.Spinner>(R.id.qualitySpinner)
        val qualityLabels = listOf(
            "720p \u00b7 4 Mbps",
            "720p \u00b7 8 Mbps",
            "1080p \u00b7 8 Mbps",
            "1080p \u00b7 12 Mbps",
            "1080p \u00b7 20 Mbps"
        )
        val qualityHeights = listOf(720, 720, 1080, 1080, 1080)
        val qualityBitrates = listOf(4_000_000, 8_000_000, 8_000_000, 12_000_000, 20_000_000)
        qualitySpinner.adapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            qualityLabels
        )
        val savedHeight = Prefs.getRecordHeight(requireContext())
        val savedBitrate = Prefs.getRecordBitrate(requireContext())
        val savedIndex = qualityHeights.indices.firstOrNull {
            qualityHeights[it] == savedHeight && qualityBitrates[it] == savedBitrate
        } ?: 2
        qualitySpinner.setSelection(savedIndex)
        qualitySpinner.setOnItemSelectedListener(object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, v: View?, position: Int, id: Long) {
                Prefs.setRecordHeight(requireContext(), qualityHeights[position])
                Prefs.setRecordBitrate(requireContext(), qualityBitrates[position])
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        })

        recordButton.setOnClickListener {
            if (RecorderState.isRecording.value) {
                val stop = Intent(requireContext(), ScreenRecorderService::class.java).apply {
                    action = ScreenRecorderService.ACTION_STOP
                }
                requireContext().startService(stop)
            } else {
                startFlow()
            }
        }

        val recycler = view.findViewById<RecyclerView>(R.id.recordingsList)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        adapter = RecordingsAdapter(
            onPlay = { playRecording(it) },
            onShare = { shareRecording(it) },
            onDelete = { confirmDelete(it) }
        )
        recycler.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            RecorderState.isRecording.collectLatest { recording ->
                updateRecordingUi(recording)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            RecorderState.lastSavedFile.collectLatest {
                refreshRecordings()
            }
        }
        updateRecordingUi(RecorderState.isRecording.value)
        refreshRecordings()
    }

    private fun updateRecordingUi(recording: Boolean) {
        if (!isAdded) return
        statusText.text = getString(
            if (recording) R.string.screen_recorder_active else R.string.screen_recorder_idle
        )
        recordButton.text = getString(
            if (recording) R.string.stop_recording else R.string.start_recording
        )
    }

    private fun startFlow() {
        if (Prefs.getRecordAudio(requireContext()) &&
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            launchProjection()
        }
    }

    private fun launchProjection() {
        val manager = requireContext()
            .getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun recordingsDir(): File =
        File(requireContext().getExternalFilesDir(Environment.DIRECTORY_MOVIES), "GuardRec")

    private fun refreshRecordings() {
        if (!isAdded) return
        val files = recordingsDir().listFiles { f -> f.isFile && f.name.endsWith(".mp4") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        adapter.submit(files)
        emptyText.visibility = if (files.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun playRecording(file: File) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            requireContext().packageName + ".fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(requireContext(), R.string.no_video_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareRecording(file: File) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            requireContext().packageName + ".fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share_recording)))
    }

    private fun confirmDelete(file: File) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_recording_title)
            .setMessage(R.string.delete_recording_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                file.delete()
                refreshRecordings()
            }
            .show()
    }

    private class RecordingsAdapter(
        private val onPlay: (File) -> Unit,
        private val onShare: (File) -> Unit,
        private val onDelete: (File) -> Unit
    ) : RecyclerView.Adapter<RecordingsAdapter.Holder>() {

        private var items: List<File> = emptyList()

        fun submit(files: List<File>) {
            items = files
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_recording, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val file = items[position]
            val date = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
                .format(Date(file.lastModified()))
            val sizeMb = file.length() / (1024.0 * 1024.0)
            holder.name.text = file.name
            holder.meta.text = String.format(Locale.getDefault(), "%s · %.1f MB", date, sizeMb)
            holder.play.setOnClickListener { onPlay(file) }
            holder.share.setOnClickListener { onShare(file) }
            holder.delete.setOnClickListener { onDelete(file) }
        }

        override fun getItemCount(): Int = items.size

        class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val name: TextView = view.findViewById(R.id.recordingName)
            val meta: TextView = view.findViewById(R.id.recordingMeta)
            val play: Button = view.findViewById(R.id.playButton)
            val share: Button = view.findViewById(R.id.shareButton)
            val delete: Button = view.findViewById(R.id.deleteButton)
        }
    }
}

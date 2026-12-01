package ru.romas.nothingschedule

import android.app.Activity
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import java.util.function.Consumer

object GroupPicker {
    @JvmStatic fun show(activity: Activity,ui: ScreenUi,chosen: Consumer<StudyGroup>) {
        val root = ui.column()
        ui.pad(root,16,0,16,10)
        val programs = Spinner(activity)
        root.addView(programs)
        val search = EditText(activity).apply {
            setSingleLine()
            hint = "Поиск по названию группы"
            setTextColor(ui.theme.text)
            setHintTextColor(ui.theme.muted)
        }
        root.addView(search)
        val scroll = ScrollView(activity)
        val list = ui.column()
        scroll.addView(list)
        root.addView(scroll,LinearLayout.LayoutParams(-1,ui.dp(292)))
        val dialog = builder(activity,ui).setTitle("Выбрать учебную группу").setView(root).setNegativeButton("Отмена",null).create()
        val groups = ArrayList<StudyGroup>()
        val programIds = ArrayList<String>()
        fun render() {
            list.removeAllViews()
            val query = search.text.toString().trim().lowercase(Schedule.RU)
            val selected = programs.selectedItemPosition
            val program = if (selected > 0 && selected < programIds.size) programIds[selected] else ""
            for (group in groups) {
                if ((program.isNotEmpty() && program != group.programId) || !group.name.lowercase(Schedule.RU).contains(query)) continue
                list.addView(ui.action(group.name,false) { dialog.dismiss(); subgroup(activity,ui,group,chosen) })
                ui.gap(list,5)
            }
            if (list.childCount == 0) list.addView(ui.text(if (groups.isEmpty()) "Загружаем каталог…" else "Группы не найдены",15,ui.theme.muted,null))
        }
        fun load() {
            groups.clear()
            groups.addAll(ScheduleRepository.catalog(activity))
            val labels = linkedMapOf("" to "Все образовательные программы")
            for (group in groups) labels[group.programId] = group.program
            programIds.clear()
            programIds.addAll(labels.keys)
            val adapter = ArrayAdapter(dialog.context,android.R.layout.simple_spinner_item,labels.values.toList())
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            programs.adapter = adapter
            render()
        }
        search.addTextChangedListener(object: TextWatcher {
            override fun beforeTextChanged(value: CharSequence?,start: Int,count: Int,after: Int) {}
            override fun onTextChanged(value: CharSequence?,start: Int,before: Int,count: Int) = render()
            override fun afterTextChanged(value: Editable?) {}
        })
        programs.onItemSelectedListener = object: AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?,view: View?,index: Int,id: Long) = render()
            override fun onNothingSelected(parent: AdapterView<*>?) = render()
        }
        dialog.show()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        load()
        ScheduleRepository.loadCatalog(activity) { ok ->
            activity.runOnUiThread {
                if (!dialog.isShowing || activity.isDestroyed || groups.isNotEmpty() && !ok) return@runOnUiThread
                if (ok) load() else {
                    list.removeAllViews()
                    list.addView(ui.text("Каталог недоступен. Проверьте подключение.",15,ui.theme.muted,null))
                }
            }
        }
    }
    @JvmStatic fun subgroup(activity: Activity,ui: ScreenUi,group: StudyGroup,chosen: Consumer<StudyGroup>) {
        val options = arrayOf("Все подгруппы","Подгруппа 1","Подгруппа 2")
        builder(activity,ui).setTitle(group.name).setItems(options) { _,index ->
            chosen.accept(group.withSubgroup(if (index == 0) "" else index.toString()))
        }.setNegativeButton("Отмена",null).show()
    }
    private fun builder(activity: Activity,ui: ScreenUi) = AlertDialog.Builder(activity,
        if (ui.theme.light) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert)
}

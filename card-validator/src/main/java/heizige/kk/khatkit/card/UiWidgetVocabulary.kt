package heizige.kk.khatkit.card

/**
 * 宿主实际渲染的 UI 组件白名单（设计文档 7.2）。
 *
 * 只收 KhatKitForm 真正实现的组件；
 * CI 用它对 card.json 的 `ui.*.widget` 做校验，未实现的不允许出现在卡片里。
 */
object UiWidgetVocabulary {
    val NODES = setOf(
        "Column", "Row", "Box", "Spacer", "Divider", "Card", "Section",
        // 设置页式分组与行（NodeTreeRenderer 已实现，见 docs/card-design-spec.md §2）
        "Group", "ListRow",
        "Text", "Markdown", "Image", "Icon", "Badge", "ProgressBar", "Canvas", "TextField", "NumberField",
        "Switch", "Checkbox", "Slider", "Select", "RadioGroup", "FilePicker", "DirPicker", "Button",
        "IconButton", "CounterButton",
        // 数值步进与选择控件（ChipRow / Dropdown 见 docs/card-dsl-chip-and-dropdown.md）
        "Stepper", "Selector", "ChipRow", "Dropdown",
    )
    val LEGACY = setOf(
        "text", "input", "number", "switch", "slider", "select", "radio",
        "file_picker", "dir_picker",
        "button", "progress", "markdown", "divider", "custom",
    )
    val ALLOWED = LEGACY + NODES

    val SOURCES = setOf("ai", "ui")
}

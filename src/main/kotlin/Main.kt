import java.awt.*
import java.nio.file.*
import java.time.LocalDate
import java.util.Properties
import javax.swing.*

data class Habit(val name: String, val days: MutableSet<LocalDate> = sortedSetOf())
private const val BED_SIZE = 10

data class GardenBed(val start: Int, val end: Int, val total: Int) {
    val number: Int get() = start / BED_SIZE + 1
    val count: Int get() = (total + BED_SIZE - 1) / BED_SIZE
}

fun gardenBed(total: Int, selected: Int): GardenBed {
    val start = if (selected in 0 until total) selected / BED_SIZE * BED_SIZE else 0
    return GardenBed(start, minOf(start + BED_SIZE, total), total)
}

fun streak(habit: Habit, today: LocalDate): Int {
    var day = if (today in habit.days) today else today.minusDays(1); var count = 0
    while (day in habit.days) { count++; day = day.minusDays(1) }; return count
}
fun stage(habit: Habit) = when { habit.days.size >= 30 -> "Flourishing tree"; habit.days.size >= 14 -> "Young tree"; habit.days.size >= 7 -> "Flowering plant"; habit.days.size >= 3 -> "Sprout"; else -> "Seedling" }
fun save(path: Path, habits: List<Habit>) {
    require(habits.size <= 100 && habits.map { it.name.lowercase() }.distinct().size == habits.size && habits.all { it.name.isNotBlank() && it.name.length <= 80 })
    val p = Properties(); p.setProperty("count", habits.size.toString())
    habits.forEachIndexed { i, h -> p.setProperty("habit.$i.name", h.name); p.setProperty("habit.$i.days", h.days.sorted().joinToString(",")) }
    val full = path.toAbsolutePath(); Files.createDirectories(full.parent); val tmp = Files.createTempFile(full.parent, "garden-", ".tmp")
    try { Files.newBufferedWriter(tmp).use { p.store(it, "Habit Garden") }; try { Files.move(tmp, full, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) } catch (e: AtomicMoveNotSupportedException) { Files.move(tmp, full, StandardCopyOption.REPLACE_EXISTING) } } finally { Files.deleteIfExists(tmp) }
}
fun load(path: Path): MutableList<Habit> {
    val p = Properties(); Files.newBufferedReader(path).use { p.load(it) }; val count = p.getProperty("count").toInt(); require(count in 0..100)
    val result = (0 until count).map { i -> Habit(p.getProperty("habit.$i.name") ?: error("Missing name"), p.getProperty("habit.$i.days", "").split(',').filter { it.isNotBlank() }.map { LocalDate.parse(it) }.toSortedSet()) }.toMutableList()
    require(result.all { it.name.isNotBlank() && it.name.length <= 80 } && result.map { it.name.lowercase() }.distinct().size == result.size); return result
}
class Garden(private val habits: () -> List<Habit>, private val selected: () -> Int) : JPanel() {
    init { preferredSize = Dimension(600, 270); background = Color(234, 245, 235) }
    override fun paintComponent(graphics: Graphics) {
        super.paintComponent(graphics)
        val g = graphics.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val grass = height - 35
        g.color = Color(133, 181, 108)
        g.fillRect(0, grass, width, 35)
        val allHabits = habits()
        val bed = gardenBed(allHabits.size, selected())
        val entries = allHabits.subList(bed.start, bed.end)
        if (entries.isEmpty()) {
            val message = "Plant a habit to start your garden."
            g.color = Color(49, 70, 57)
            g.drawString(message, (width - g.fontMetrics.stringWidth(message)) / 2, grass / 2)
        }
        entries.forEachIndexed { i, h ->
            val x = (2 * i + 1) * width / (2 * entries.size)
            val growth = minOf(150, 15 + h.days.size * 5)
            val radius = minOf(30, 9 + h.days.size, width / (2 * entries.size) - 2).coerceAtLeast(1)
            val active = bed.start + i == selected()
            val canopy = grass - growth
            g.color = Color(86, 115, 66)
            g.fillRect(x - 3, canopy, 6, growth)
            g.color = if (active) Color(24, 133, 104) else Color(72, 161, 94)
            g.fillOval(x - radius, canopy - radius, radius * 2, radius * 2)
            if (active) {
                g.color = Color(26, 86, 63)
                g.drawOval(x - radius - 3, canopy - radius - 3, radius * 2 + 6, radius * 2 + 6)
            }
            g.color = Color(49, 70, 57)
            val label = fitPlantName(h.name, g.fontMetrics, width / entries.size - 10)
            g.drawString(label, x - g.fontMetrics.stringWidth(label) / 2, height - 12)
        }
        g.dispose()
    }
}

private fun fitPlantName(name: String, font: FontMetrics, width: Int): String {
    if (font.stringWidth(name) <= width) return name
    if (font.stringWidth("…") > width) return ""
    val codePoints = name.codePoints().toArray()
    for (length in codePoints.size - 1 downTo 1) {
        val label = String(codePoints, 0, length) + "…"
        if (font.stringWidth(label) <= width) return label
    }
    return "…"
}

fun main(args: Array<String>) {
    if (args.contains("--self-test")) {
        val today = LocalDate.of(2030, 1, 10); val h = Habit("Read", sortedSetOf(today.minusDays(2), today.minusDays(1))); check(streak(h, today) == 2); h.days += today; check(streak(h, today) == 3); check(streak(h, today.plusDays(2)) == 0); check(stage(h) == "Sprout")
        check(!h.days.add(today))
        check(streak(h, today.plusDays(1)) == 3)
        check(gardenBed(0, -1) == GardenBed(0, 0, 0))
        check(gardenBed(22, 9) == GardenBed(0, 10, 22))
        check(gardenBed(22, 10) == GardenBed(10, 20, 22))
        check(gardenBed(22, 21) == GardenBed(20, 22, 22))
        val dir = Files.createTempDirectory("garden-test"); val path = dir.resolve("garden.properties"); try { save(path, listOf(h)); check(load(path) == listOf(h)) } finally { Files.deleteIfExists(path); Files.deleteIfExists(dir) }; println("Streaks, day rollover, garden beds, growth stage and persistence passed"); return
    }
    val path = Path.of(args.firstOrNull() ?: "garden.properties")
    SwingUtilities.invokeLater {
        var habits = mutableListOf<Habit>(); try { if (Files.exists(path)) habits = load(path) } catch (e: Exception) { JOptionPane.showMessageDialog(null, "Cannot load garden: ${e.message}"); return@invokeLater }
        val frame = JFrame("Habit Garden").apply { defaultCloseOperation = JFrame.EXIT_ON_CLOSE; setSize(850, 650) }; val root = JPanel(BorderLayout(12, 12)).apply { border = BorderFactory.createEmptyBorder(18, 18, 18, 18) }; frame.contentPane = root
        val model = DefaultListModel<String>()
        val list = JList(model).apply { selectionMode = ListSelectionModel.SINGLE_SELECTION }
        val garden = Garden({ habits }, { list.selectedIndex })
        val previous = JButton("Previous bed")
        val next = JButton("Next bed")
        val bedLabel = JLabel()
        val gardenPanel = JPanel(BorderLayout())
        gardenPanel.add(garden, BorderLayout.CENTER)
        gardenPanel.add(JPanel(FlowLayout(FlowLayout.LEADING)).apply {
            add(previous)
            add(next)
            add(bedLabel)
        }, BorderLayout.SOUTH)
        root.add(gardenPanel, BorderLayout.NORTH)
        root.add(JScrollPane(list), BorderLayout.CENTER)

        val plant = JButton("Plant a habit")
        val checkIn = JButton("Check in today")
        val undo = JButton("Undo today's check-in")
        root.add(JPanel().apply { add(plant); add(checkIn); add(undo) }, BorderLayout.SOUTH)
        var displayedDay = LocalDate.now()
        fun refreshSelection() {
            val bed = gardenBed(habits.size, list.selectedIndex)
            val selected = habits.getOrNull(list.selectedIndex)
            val checkedIn = selected?.days?.contains(displayedDay) == true
            previous.isEnabled = bed.start > 0
            next.isEnabled = bed.end < habits.size
            bedLabel.text = if (habits.isEmpty()) "No habits yet" else
                "Bed ${bed.number} of ${bed.count} · Plants ${bed.start + 1}–${bed.end} of ${bed.total}"
            plant.isEnabled = habits.size < 100
            checkIn.isEnabled = selected != null && !checkedIn
            undo.isEnabled = checkedIn
            garden.repaint()
        }

        fun draw(selection: Int = list.selectedIndex) {
            displayedDay = LocalDate.now()
            model.clear()
            habits.forEach {
                val state = if (displayedDay in it.days) "✓" else "○"
                model.addElement("$state ${it.name} · ${streak(it, displayedDay)} day streak · ${it.days.size} check-ins · ${stage(it)}")
            }
            if (selection in habits.indices) {
                list.selectedIndex = selection
                list.ensureIndexIsVisible(selection)
            }
            refreshSelection()
        }

        fun change(selectionAfterSave: Int = list.selectedIndex, action: () -> Unit) {
            val old = habits.map { Habit(it.name, it.days.toSortedSet()) }.toMutableList()
            val selection = list.selectedIndex
            try {
                action()
                save(path, habits)
                draw(selectionAfterSave)
            } catch (e: Exception) {
                habits = old
                draw(selection)
                JOptionPane.showMessageDialog(frame, e.message)
            }
        }

        fun select(index: Int) {
            if (index in habits.indices) {
                list.selectedIndex = index
                list.ensureIndexIsVisible(index)
            }
        }

        previous.addActionListener { select(gardenBed(habits.size, list.selectedIndex).start - BED_SIZE) }
        next.addActionListener { select(gardenBed(habits.size, list.selectedIndex).end) }
        plant.addActionListener {
            val name = JOptionPane.showInputDialog(frame, "Habit name:")?.trim()
            if (!name.isNullOrEmpty()) change(habits.size) { habits.add(Habit(name)) }
        }
        checkIn.addActionListener {
            habits.getOrNull(list.selectedIndex)?.let { habit ->
                val today = LocalDate.now()
                if (today !in habit.days) change { habit.days.add(today) }
            }
        }
        undo.addActionListener {
            habits.getOrNull(list.selectedIndex)?.let { habit ->
                val today = LocalDate.now()
                if (today in habit.days) change { habit.days.remove(today) }
            }
        }
        list.addListSelectionListener { refreshSelection() }
        val dayRefresh = Timer(15_000) { if (LocalDate.now() != displayedDay) draw() }
        frame.addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowClosed(event: java.awt.event.WindowEvent) = dayRefresh.stop()
        })
        dayRefresh.start()
        draw()
        frame.setLocationRelativeTo(null)
        frame.isVisible = true
    }
}

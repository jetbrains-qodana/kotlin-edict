/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
fun StringBuilder.appendLineValue(value: CharSequence?): StringBuilder = append(value).append('\n')

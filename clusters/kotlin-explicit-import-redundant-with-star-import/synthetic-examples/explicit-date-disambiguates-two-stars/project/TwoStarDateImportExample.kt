import java.sql.*
import java.util.*
import java.util.Date

private fun readDate(result: ResultSet): Date = Date(result.getLong(1))

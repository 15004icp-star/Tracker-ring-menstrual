package app.anillo.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow

// Las tablas siguen las hojas de Google Sheets (ANILLOS, INCIDENCIAS, DIARIO)
// para poder sincronizarlas en la fase 2.

@Entity(tableName = "anillos")
data class Anillo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val puestoEl: LocalDateTime,
    val quitadoEl: LocalDateTime? = null,
    val notas: String = "",
)

@Entity(tableName = "incidencias")
data class Incidencia(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val anilloId: Long,
    val tipo: String = "ANILLO_FUERA",
    /** null = no se sabe cuándo salió (regla R4). */
    val fueraDesde: LocalDateTime?,
    val reinsertadoEl: LocalDateTime? = null,
    val relacionesEnRiesgo: Boolean = false,
    val regla: String? = null,
    val preservativoHasta: LocalDateTime? = null,
    val notas: String = "",
)

@Entity(tableName = "diario")
data class EntradaDiario(
    @PrimaryKey val fecha: LocalDate,
    val sangrado: Int = 0,
    val dolor: Int = 0,
    val animo: Int = 0,
    val sintomas: String = "",
    val relaciones: Boolean = false,
    val notas: String = "",
)

class Conversores {
    @TypeConverter fun deFechaHora(v: String?): LocalDateTime? = v?.let(LocalDateTime::parse)
    @TypeConverter fun aFechaHora(v: LocalDateTime?): String? = v?.toString()
    @TypeConverter fun deFecha(v: String?): LocalDate? = v?.let(LocalDate::parse)
    @TypeConverter fun aFecha(v: LocalDate?): String? = v?.toString()
}

@Dao
interface AnilloDao {
    @Query("SELECT * FROM anillos ORDER BY puestoEl DESC LIMIT 1")
    fun actual(): Flow<Anillo?>

    @Query("SELECT * FROM anillos ORDER BY puestoEl DESC LIMIT 1")
    suspend fun actualAhora(): Anillo?

    @Insert suspend fun insertarAnillo(a: Anillo): Long
    @Update suspend fun actualizarAnillo(a: Anillo)

    @Query("SELECT * FROM incidencias WHERE reinsertadoEl IS NULL AND regla IS NULL ORDER BY id DESC LIMIT 1")
    fun incidenciaAbierta(): Flow<Incidencia?>

    @Query("SELECT * FROM incidencias WHERE reinsertadoEl IS NULL AND regla IS NULL ORDER BY id DESC LIMIT 1")
    suspend fun incidenciaAbiertaAhora(): Incidencia?

    @Query("SELECT * FROM incidencias ORDER BY id DESC")
    fun incidencias(): Flow<List<Incidencia>>

    @Insert suspend fun insertarIncidencia(i: Incidencia): Long
    @Update suspend fun actualizarIncidencia(i: Incidencia)

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun guardar(e: EntradaDiario)

    @Query("SELECT * FROM diario WHERE fecha = :fecha")
    fun entrada(fecha: LocalDate): Flow<EntradaDiario?>

    @Query("SELECT fecha FROM diario")
    fun fechasDiario(): Flow<List<LocalDate>>

    // Para la copia en Google Sheets: todo, y un aviso cada vez que algo cambia.
    @Query("SELECT * FROM anillos ORDER BY puestoEl") suspend fun todosAnillos(): List<Anillo>
    @Query("SELECT * FROM incidencias ORDER BY id") suspend fun todasIncidencias(): List<Incidencia>
    @Query("SELECT * FROM diario ORDER BY fecha") suspend fun todoDiario(): List<EntradaDiario>
    @Query("SELECT (SELECT COUNT(*) FROM anillos) + (SELECT COUNT(*) FROM incidencias) + (SELECT COUNT(*) FROM diario)")
    fun cambios(): Flow<Int>

    // Para restaurar desde la hoja.
    @Query("DELETE FROM anillos") suspend fun borrarAnillos()
    @Query("DELETE FROM incidencias") suspend fun borrarIncidencias()
    @Query("DELETE FROM diario") suspend fun borrarDiario()
    @Insert suspend fun insertarAnillos(a: List<Anillo>)
    @Insert suspend fun insertarIncidencias(i: List<Incidencia>)
    @Insert suspend fun insertarDiario(e: List<EntradaDiario>)

    @Query("DELETE FROM diario WHERE fecha = :fecha")
    suspend fun borrarEntrada(fecha: LocalDate)
}

@Database(entities = [Anillo::class, Incidencia::class, EntradaDiario::class], version = 1, exportSchema = true)
@TypeConverters(Conversores::class)
abstract class AnilloDb : RoomDatabase() {
    abstract fun dao(): AnilloDao

    companion object {
        @Volatile private var instancia: AnilloDb? = null
        fun get(ctx: Context): AnilloDb = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(ctx.applicationContext, AnilloDb::class.java, "anillo.db")
                .build().also { instancia = it }
        }
    }
}

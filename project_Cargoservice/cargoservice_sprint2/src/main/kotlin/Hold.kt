package main.kotlin

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import main.kotlin.Hold.Companion.DEFAULT_CONFIG_FILE
import main.kotlin.Hold.Companion.createHoldFromConfig
import main.kotlin.serializer.HoldDeserializer
import org.json.JSONObject
import main.kotlin.serializer.gson
import java.io.File
import java.nio.file.Paths

class Hold(
    map: Map<String, ISlot>,
    override val ioPort: ISlot,
    override val slot5: ISlot,
    home: IPoint,
): IHold(){

    private val slotMap: Map<String, ISlot> = map + (ioPort.id to ioPort) + (slot5.id to slot5)

    private val pointMap = slotMap.mapValues{ (_, value) ->
        value.point
    } + mapOf(
        "home" to home,
        slot5.id to slot5.point,
        ioPort.id to ioPort.point
    )

    override fun toString(): String {
        val obj = JSONObject()
        slotMap.forEach { (key, slot) ->
            obj.put(key, slot.status)
        }
        obj.put("slot5", slot5.status)
        return "'$obj'"
    }
    override fun getFreeSlot() = slotMap.values.filter {
        it.id !in listOf(ioPort.id, slot5.id)
    }.firstOrNull { it.status == ISlot.Status.FREE }
    override fun getPoint(id: String) = pointMap[id]
    override fun changeStatus(id: String, status: String){
        runCatching{ ISlot.Status.valueOf(status) }.getOrNull()?.let{
            slotMap[id]?.status = it
        }
    }

    companion object{

        val DEFAULT_CONFIG_FILE = File(Paths.get(
                    "src",
                    "main",
                    "resources",
                    "HoldMap.json"
                ).toString())

        fun createHoldFromConfig(file: File = DEFAULT_CONFIG_FILE): Hold {
            val json = file.readText()
            val hold = gson.fromJson(json, Hold::class.java)
            requireNotNull(hold) { "Error while deserializing Hold json" }
            return hold
        }
    }

}

fun main() {
    print(createHoldFromConfig(DEFAULT_CONFIG_FILE).toString())
}

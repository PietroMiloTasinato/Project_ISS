import network
from machine import Pin
import asyncio
from time import sleep
from secrets import WIFI_SSID, WIFI_PASSWORD
from picozero import DistanceSensor

SONAR_PORT = 8012
LED_PORT = 8014
DFREE = 0.8

led = Pin("LED", Pin.OUT)
sensor = DistanceSensor(echo=15, trigger=14)
blink_task = None

def reply(msgid, n):
    return f'msg({msgid}, reply, picow, sonar_handler, {msgid}(0), {n})\n'

async def blink():
    try:
        while True:
            led.toggle()
            await asyncio.sleep(0.3)
    finally:
        led.off()

async def measure():
    fail_flag = 0
    container_flag = 0
    for i in range(30):
        distance = sensor.distance
        print("distanza rilevata dal sonar: {}, {}".format(distance, i))
        if distance < DFREE / 2:
            fail_flag = 0
            if container_flag == 2:
                return "p_container_detected"
            container_flag += 1
        if distance > DFREE:
            container_flag = 0
            if fail_flag == 2:
                return "p_sonar_failure"
            fail_flag += 1
        await asyncio.sleep(1)
    return "p_sonar_timeout"

async def recalibrate():
    while sensor.distance > DFREE:
        print("distanza rilevata: {}, deve essere <= {}".format(sensor.distance, DFREE))
        await asyncio.sleep(0.5)

async def handle_sonar(reader, writer):
    n = 1
    try:
        
        while True:
            
            line = await reader.readline()
            if not line:                      # client disconnected
                break
            request = line.decode()
            print("Messaggio ricevuto:", request)
            if "start_measure" in request:
                outcome = await measure()
            elif "recalibrate_sonar" in request:
                await recalibrate()
                outcome = "p_sonar_recalibrated"
            else:
                continue
            msg = reply(outcome, n)
            print(msg)
            writer.write(msg.encode())
            await writer.drain()
            n += 1
            
    except Exception as e:
        print("Errore sonar:", e)
    finally:
        writer.close()
        await writer.wait_closed()

async def handle_led(reader, writer):
    global blink_task
    try:
        while True:
            line = await reader.readline()
            if not line:
                break
            request = line.decode()
            print("Messaggio ricevuto:", request)
            if "blink_led" in request:
                if blink_task is None:
                    blink_task = asyncio.create_task(blink())
            elif "stop_blink" in request:
                if blink_task is not None:
                    blink_task.cancel()
                    blink_task = None
    except Exception as e:
        print("Errore led:", e)
    finally:
        writer.close()
        await writer.wait_closed()

async def main():
    await asyncio.start_server(handle_sonar, "172.20.10.2", SONAR_PORT, backlog=2)
    await asyncio.start_server(handle_led, "172.20.10.2", LED_PORT, backlog=2)
    print("Server in ascolto sulle porte:", SONAR_PORT, LED_PORT)
    while True:
        await asyncio.sleep(60)

wlan = network.WLAN(network.STA_IF)
wlan.active(True)
wlan.config(pm=0xa11140)    # optional: disable Wi-Fi power saving, see below
wlan.connect(WIFI_SSID, WIFI_PASSWORD)
print("Connessione al Wi-Fi...")
while not wlan.isconnected():
    sleep(1)
    print(".")
print("Connesso! Indirizzo IP del PicoW:", wlan.ifconfig()[0])

asyncio.run(main())


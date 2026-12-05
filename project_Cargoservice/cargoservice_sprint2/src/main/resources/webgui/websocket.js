const ws = new WebSocket("ws://"+ window.location.host +"/webgui");
const pushButton = document.getElementById("push_button")
pushButton.addEventListener('click', () => {
	ws.send("request_to_load")
})
const requestStatusSpan = document.getElementById("request-state")
const slotAssignedSpan = document.getElementById("slot-assigned")
const serviceStatus = document.getElementById("service_status")
const table = document.getElementById("table")
ws.onopen = () => {
	console.log("Web Socket opened")
}
ws.onmessage = (m) => {
	try {
		console.log(m.data)
		const message = JSON.parse(m.data)
		if(message.slot) {
			slotAssignedSpan.innerText = message.slot
		}
		if(message.state) {
			requestStatusSpan.innerText = message.state
		}
		if(message.service_status){
			serviceStatus.innerText = message.service_status ?? "Unknown"
		}
		if(message.hold_status){
			updateTable(message.hold_status)
		}
	} catch(e){
		console.error(e)
	}
}

function updateTable(data){
	table.querySelectorAll("td[id]").forEach((element) => {
		if(data[element.id]) {
			element.innerText = data[element.id].charAt(0) + data[element.id].slice(1).toLowerCase()
		} else {
			element.innerText = "Unknown"
		}
	})
}
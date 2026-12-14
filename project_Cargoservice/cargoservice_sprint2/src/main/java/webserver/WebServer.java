package webserver;

import com.google.gson.Gson;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsMessageContext;
import kotlin.text.Regex;
import org.eclipse.jetty.websocket.api.Session;
import org.json.JSONObject;
import unibo.basicomm23.interfaces.IApplMessage;
import unibo.basicomm23.interfaces.IObserver;
import unibo.basicomm23.interfaces.Interaction;
import unibo.basicomm23.msg.ApplMessage;
import unibo.basicomm23.msg.ProtocolType;
import unibo.basicomm23.utils.CommUtils;
import unibo.basicomm23.utils.Connection;
import unibo.basicomm23.utils.ConnectionFactory;
import unibo.basicomm23.ws.WsConnection;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Semaphore;

public class WebServer {

	private static Javalin webServer = null;
	private static final String requestToLoad = "request_to_load";
	private static final Map<String, WsConnectContext> webGuiCtxMap = new HashMap<>();
	private static volatile Interaction tcpIoPortConn = null;
	private static volatile boolean pollingActivate = true;
	private static Semaphore semaphore = new Semaphore(1);
	private static String serviceStatus = null;
	private static String holdStatus = null;

	public static void setUpWebServer() throws Exception {
		if (webServer == null) {
			webServer = Javalin.create(javalinConfig -> {
				javalinConfig.jetty.modifyWebSocketServletFactory(factory ->
						factory.setIdleTimeout(Duration.ZERO));
				javalinConfig.staticFiles.add(staticFileConfig -> {
					staticFileConfig.directory = "/webgui";
					staticFileConfig.location = Location.CLASSPATH;
				});
			}).start(8010);
		}
		webServer.get("/", ctx -> {
			try(InputStream inputStream = WebServer.class.getResourceAsStream("/webgui/webgui.html")) {
				if (inputStream != null) {
					String content = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
					ctx.html(content);
				} else {
					ctx.status(404).result("File not found.");
				}
			} catch(Exception e){
				ctx.status(404).result("File not found.");
			}
		});
		webServer.ws("/webgui", ws -> {
			ws.onConnect( ctx -> {
				webGuiCtxMap.put(ctx.sessionId(), ctx);
				if(serviceStatus != null){
					ctx.send(serviceStatus);
				}
				if(holdStatus != null){
					ctx.send(holdStatus);
				}
				CommUtils.outgreen("server: connection established");
			});
			ws.onMessage(ctx -> {
				String message = ctx.message();
				if(message.equals(requestToLoad) && tcpIoPortConn != null){
					IApplMessage dispatch = CommUtils.buildDispatch(
							"webgui",
							"press_button",
							"press_button('" + ctx.sessionId() + "')",
							"ioport");
					tcpIoPortConn.forward(dispatch);
					CommUtils.outcyan("Message from webgui: " + dispatch);
				}
			});
			ws.onClose(ctx -> {
				webGuiCtxMap.remove(ctx.sessionId());
				CommUtils.outcyan("server: connection closed");
			});
		});
		webServer.ws("/ioport", ws -> {
			ws.onConnect(ctx -> {
				CommUtils.outcyan("io port linked: " + ctx);
			});
			ws.onMessage(ctx -> {
				String rawMessage = ctx.message();
				try {
					IApplMessage message = ApplMessage.buildFromStruct(rawMessage);
					String jsonMessage = handleIoPortMessage(message);
					String sessionId = extractSessionId(message);
					if(webGuiCtxMap.containsKey(sessionId)) {
						webGuiCtxMap.get(sessionId).send(jsonMessage);
					}
				} catch (Exception e) {
					CommUtils.outcyan("Mesage structure incorrect: " + rawMessage);
                }
			});
			ws.onClose(ctx -> {
				CommUtils.outcyan("Io port connection closed.");
				tcpIoPortConn = null;
				startPollingIoPort();
			});
		});
		webServer.ws("/display", ws -> {
			ws.onConnect(ctx -> {
				CommUtils.outcyan("Display linked: " + ctx);
			});
			ws.onMessage(ctx -> {
				String rawMessage = ctx.message();
				try {
					IApplMessage message = ApplMessage.buildFromStruct(rawMessage);
					String content = message.msgContent().replace("'", "");
					String jsonMessage;
					if(Objects.equals(message.msgId(), "update_service")) {
						jsonMessage = "{\"service_status\":\"" + content + "\"}";
						serviceStatus = jsonMessage;
					} else if (Objects.equals(message.msgId(), "update_hold")) {
						jsonMessage = "{\"hold_status\":" + content + "}";
						holdStatus = jsonMessage;
					} else throw new IllegalArgumentException("Invalid message id");
					CommUtils.outcyan("Mesage to display: " + jsonMessage);
					for (WsConnectContext webGuiCtx : webGuiCtxMap.values()) {
						webGuiCtx.send(jsonMessage);
					}
				} catch (Exception e) {
					CommUtils.outcyan("Mesage structure incorrect: " + rawMessage);
				}
			});
			ws.onClose(ctx -> {
				holdStatus = null;
				serviceStatus = null;
				CommUtils.outcyan("Display connection closed.");
			});
		});
		startPollingIoPort();
	}

	private static void startPollingIoPort(){
		new Thread(() -> {
			try {
				while (tcpIoPortConn == null) {
					tcpIoPortConn = ConnectionFactory.createClientSupport23(ProtocolType.tcp, "localhost", "8000");
					Thread.sleep(2000);
				}
				IApplMessage dispatch = CommUtils.buildDispatch("webgui", "link_webgui", "link_webgui(0)", "ioport");
				tcpIoPortConn.forward(dispatch);
			} catch (Exception e) {
				CommUtils.outyellow("Io port scanning thread crashed: " + e);
			}
		}).start();
	}

	private static String handleIoPortMessage(IApplMessage message) throws IllegalArgumentException{
		JSONObject obj = new JSONObject();

		switch(message.msgId()){
			case "accepted" -> {
				obj.put("state", "Accepted");
				int firstParenthesis = message.msgContent().indexOf("slot");
				String slot = message.msgContent().substring(firstParenthesis, message.msgContent().length() - 1);
				obj.put("slot", slot);
			}
			case "rejected" -> {
				obj.put("state", "Rejected");
				obj.put("slot", "No slot assigned");
			}
			case "retrylater" -> {
				obj.put("state", "Retry later");
				obj.put("slot", "No slot assigned");
			}
			case "completed" -> {
				int secondArgIdx = message.msgContent().lastIndexOf(",");
				String reason = message.msgContent().substring(secondArgIdx + 1, message.msgContent().length() - 1);
				obj.put("state", reason.replace("'", ""));
				obj.put("slot", "No slot assigned");
			}
            default -> throw new IllegalArgumentException();
		}
		return obj.toString();
	}

	private static String extractSessionId(IApplMessage message) throws IndexOutOfBoundsException{
		String content = message.msgContent();
		int firstIndex = content.indexOf('(') + 1;
		int lastIndex = content.indexOf(',');
		if(lastIndex == -1) lastIndex = content.indexOf(')');
		return content.substring(firstIndex, lastIndex).replace("'", "");
	}
	
	public static void main(String[] args) throws Exception {
		setUpWebServer();
	}
}

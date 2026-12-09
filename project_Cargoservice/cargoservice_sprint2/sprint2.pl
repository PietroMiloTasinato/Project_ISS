%====================================================================================
% sprint2 description   
%====================================================================================
request( request_to_load, request_to_load(ARG) ).
reply( retrylater, retrylater(ARG) ).  %%for request_to_load
reply( rejected, rejected(ARG) ).  %%for request_to_load
reply( engaged, engaged(Session,SLOT) ).  %%for request_to_load
dispatch( loading_completed, loading_completed(ARG) ).
request( ask_for_slot, ask_for_slot(ARG) ).
reply( slot_assigned, slot_assigned(ID) ).  %%for ask_for_slot
reply( hold_full, hold_full(ARG) ).  %%for ask_for_slot
request( ask_for_point, ask_for_point(ID) ).
reply( point_found, point_found(X,Y,D) ).  %%for ask_for_point
reply( point_not_found, point_not_found(ARG) ).  %%for ask_for_point
dispatch( change_slot_status, change_slot_status(SlotId,Status) ).
dispatch( start_blinking, start_blinking(ARG) ).
dispatch( stop_blinking, stop_blinking(ARG) ).
request( detect_container, detect_container(ARG) ).
reply( container_detected, container_detected(ARG) ).  %%for detect_container
reply( sonar_timeout, sonar_timeout(ARG) ).  %%for detect_container
reply( sonar_failure, sonar_failure(ARG) ).  %%for detect_container
request( recalibrate_sonar, recalibrate_sonar(ARG) ).
reply( sonar_recalibrated, sonar_recalibrated(ARG) ).  %%for recalibrate_sonar
dispatch( setrobotstate, setpos(X,Y,D) ).
request( moverobot, moverobot(TARGETX,TARGETY,STEPTIME) ).
reply( moverobotdone, moverobotdone(ARG) ).  %%for moverobot
reply( moverobotfailed, moverobotfailed(PLANDONE,PLANTODO) ).  %%for moverobot
request( setdirection, dir(D) ).
reply( setdirectiondone, pos(PX,PY) ).  %%for setdirection
request( tuneAtHome, tuneAtHome(ARG) ).
reply( tuneDone, tuneDone(ARG) ).  %%for tuneAtHome
event( service_status, service_status(ARG) ).
event( hold_status, hold_status(STATUS) ).
dispatch( press_button, press_button(ARG) ).
dispatch( link_webgui, link_webgui(ARG) ).
%====================================================================================
context(ctx_cargoservice, "localhost",  "TCP", "8000").
context(ctx_smartrobot, "127.0.0.1",  "TCP", "8020").
 qactor( robotsmart, ctx_smartrobot, "external").
  qactor( robotmnemo, ctx_smartrobot, "external").
  qactor( cargoservice, ctx_cargoservice, "it.unibo.cargoservice.Cargoservice").
 static(cargoservice).
  qactor( hold, ctx_cargoservice, "it.unibo.hold.Hold").
 static(hold).
  qactor( ioport, ctx_cargoservice, "it.unibo.ioport.Ioport").
 static(ioport).
  qactor( sonar_handler, ctx_cargoservice, "it.unibo.sonar_handler.Sonar_handler").
 static(sonar_handler).
  qactor( led_handler, ctx_cargoservice, "it.unibo.led_handler.Led_handler").
 static(led_handler).

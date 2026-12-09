### conda install diagrams
from diagrams import Cluster, Diagram, Edge
from diagrams.custom import Custom
import os
os.environ['PATH'] += os.pathsep + 'C:/Program Files/Graphviz/bin/'

graphattr = {     #https://www.graphviz.org/doc/info/attrs.html
    'fontsize': '22',
}

nodeattr = {   
    'fontsize': '22',
    'bgcolor': 'lightyellow'
}

eventedgeattr = {
    'color': 'red',
    'style': 'dotted'
}
evattr = {
    'color': 'darkgreen',
    'style': 'dotted'
}
with Diagram('sprint2Arch', show=False, outformat='png', graph_attr=graphattr) as diag:
  with Cluster('env'):
     sys = Custom('','./qakicons/system.png')
### see https://renenyffenegger.ch/notes/tools/Graphviz/attributes/label/HTML-like/index
     with Cluster('ctx_cargoservice', graph_attr=nodeattr):
          cargoservice=Custom('cargoservice','./qakicons/symActorWithobjSmall.png')
          hold=Custom('hold','./qakicons/symActorWithobjSmall.png')
          ioport=Custom('ioport','./qakicons/symActorWithobjSmall.png')
          sonar_handler=Custom('sonar_handler','./qakicons/symActorWithobjSmall.png')
          led_handler=Custom('led_handler','./qakicons/symActorWithobjSmall.png')
     with Cluster('ctx_smartrobot', graph_attr=nodeattr):
          robotsmart=Custom('robotsmart(ext)','./qakicons/externalQActor.png')
          robotmnemo=Custom('robotmnemo(ext)','./qakicons/externalQActor.png')
     cargoservice >> Edge( label='service_status', **eventedgeattr, decorate='true', fontcolor='red') >> sys
     hold >> Edge( label='hold_status', **eventedgeattr, decorate='true', fontcolor='red') >> sys
     sys >> Edge( label='hold_status', **evattr, decorate='true', fontcolor='darkgreen') >> ioport
     sys >> Edge( label='service_status', **evattr, decorate='true', fontcolor='darkgreen') >> ioport
     ioport >> Edge(color='magenta', style='solid', decorate='true', label='<request_to_load<font color="darkgreen"> retrylater rejected engaged</font> &nbsp; >',  fontcolor='magenta') >> cargoservice
     cargoservice >> Edge(color='magenta', style='solid', decorate='true', label='<moverobot<font color="darkgreen"> moverobotdone moverobotfailed</font> &nbsp; tuneAtHome<font color="darkgreen"> tuneDone</font> &nbsp; >',  fontcolor='magenta') >> robotsmart
     cargoservice >> Edge(color='magenta', style='solid', decorate='true', label='<detect_container<font color="darkgreen"> container_detected sonar_timeout sonar_failure</font> &nbsp; recalibrate_sonar<font color="darkgreen"> sonar_recalibrated</font> &nbsp; >',  fontcolor='magenta') >> sonar_handler
     cargoservice >> Edge(color='magenta', style='solid', decorate='true', label='<setdirection<font color="darkgreen"> setdirectiondone</font> &nbsp; >',  fontcolor='magenta') >> robotmnemo
     cargoservice >> Edge(color='magenta', style='solid', decorate='true', label='<ask_for_slot<font color="darkgreen"> slot_assigned hold_full</font> &nbsp; ask_for_point<font color="darkgreen"> point_found point_not_found</font> &nbsp; >',  fontcolor='magenta') >> hold
     ioport >> Edge(color='blue', style='solid',  decorate='true', label='<link_webgui &nbsp; >',  fontcolor='blue') >> cargoservice
     cargoservice >> Edge(color='blue', style='solid',  decorate='true', label='<stop_blinking &nbsp; start_blinking &nbsp; >',  fontcolor='blue') >> led_handler
     cargoservice >> Edge(color='blue', style='solid',  decorate='true', label='<setrobotstate &nbsp; >',  fontcolor='blue') >> robotsmart
     cargoservice >> Edge(color='blue', style='solid',  decorate='true', label='<loading_completed &nbsp; >',  fontcolor='blue') >> ioport
     ioport >> Edge(color='blue', style='solid',  decorate='true', label='<link_webgui &nbsp; >',  fontcolor='blue') >> hold
     cargoservice >> Edge(color='blue', style='solid',  decorate='true', label='<change_slot_status &nbsp; >',  fontcolor='blue') >> hold
diag

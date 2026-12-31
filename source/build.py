# puts the font and the Navigator into the page
import base64,sys
f=base64.b64encode(open(sys.argv[1],'rb').read()).decode()
open('ui.html','w').write(open('ui.src.html').read().replace('__NAV__',open('nav.js').read()).replace('__LOOK__',open('look.js').read()).replace('__VOICE__',open('voice.js').read()).replace('__DOCK__',open('dock.js').read()).replace('__SCAN__',open('scan.js').read()).replace('__PLANET__',open('planet.js').read()).replace('__FONT__',f).replace('__ORB__',base64.b64encode(open('orbitron.woff2','rb').read()).decode()))

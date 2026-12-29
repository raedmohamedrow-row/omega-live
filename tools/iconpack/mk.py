import math,os,subprocess,shutil,sys
from playwright.sync_api import sync_playwright
S=288
def sq(r,n=4.6,c=S/2):
    P=[]
    for k in range(240):
        t=2*math.pi*k/240; a,b=math.cos(t),math.sin(t)
        P.append(f'{c+r*math.copysign(abs(a)**(2/n),a):.2f} {c+r*math.copysign(abs(b)**(2/n),b):.2f}')
    return 'M'+'L'.join(P)+'Z'
D=sq(141); W='fill="none" stroke="{g}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"'
def st(d,w=2): return f'<path d="{d}" fill="none" stroke="currentColor" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>'
F=lambda d,o=1:f'<path d="{d}" fill="currentColor" fill-rule="evenodd" fill-opacity="{o}"/>'
teeth=''.join(f'<rect x="10.4" y="2.2" width="3.2" height="5" rx="1.2" fill="currentColor" transform="rotate({a} 12 12)"/>' for a in range(0,360,45))
G={
'phone':('#22C55E',F('M6.6 3.2h2.2c.6 0 1.100.4 1.300.9l1.200 3c.2.6 0 1.200-.4 1.600L9.300 10.100a11.500 11.500 0 0 0 4.600 4.600l1.400-1.600c.4-.4 1-.6 1.600-.4l3 1.200c.5.2.9.7.9 1.300v2.200c0 1.900-1.500 3.400-3.400 3.300C9.700 20.200 3.800 14.300 3.300 6.600 3.200 4.700 4.700 3.200 6.600 3.200z')),
'chat':('#1E90FF',F('M12 3.500c5.200 0 9.200 3.300 9.200 7.600s-4 7.600-9.200 7.600c-1 0-2-.1-2.900-.4-1.200 1-2.800 1.800-4.700 1.900.8-1 1.200-2.100 1.300-3.200-1.800-1.400-2.900-3.500-2.900-5.900 0-4.300 4-7.600 9.200-7.600z')),
'cam':('#F0506E',F('M9.200 4.500h5.600l1.500 2.200h2.500c1.500 0 2.700 1.200 2.700 2.700v7.400c0 1.500-1.200 2.700-2.700 2.700H5.200c-1.500 0-2.700-1.200-2.700-2.700V9.400c0-1.500 1.200-2.700 2.700-2.700h2.500zM12 8.700a4.300 4.300 0 1 0 0 8.600 4.300 4.300 0 0 0 0-8.600z')+'<circle cx="12" cy="13" r="2.500" fill="currentColor"/>'),
'photo':('#D946B8',F('M5.700 3.500h12.600a2.700 2.700 0 0 1 2.700 2.700v6.300l-2.300-2.200c-.8-.8-2-.8-2.800 0l-3.700 3.800-1.700-1.600c-.8-.8-2-.8-2.800 0L3 17V6.200a2.700 2.700 0 0 1 2.700-2.700zM8.300 6.600a1.900 1.900 0 1 0 0 3.800 1.900 1.900 0 0 0 0-3.800z')+F('M3.200 19.200l5.900-5.300 3.100 2.900 5-5 3.800 3.700v2.300a2.700 2.700 0 0 1-2.700 2.700H5.700c-1.100 0-2.100-.5-2.500-1.300z',.7)),
'gear':('#6B7C93',teeth+F('M12 4.800a7.200 7.200 0 1 0 0 14.400 7.200 7.200 0 0 0 0-14.400zM12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z')),
'clock':('#7C5CFF',F('M12 2.800a9.200 9.200 0 1 0 0 18.400 9.200 9.200 0 0 0 0-18.400zM11 6.800h2v4.700l3.300 2-1 1.700L11 12.600z')),
'cal':('#14B8A6',F('M7 2.600h2v1.600h6V2.600h2v1.600h1.300A2.700 2.700 0 0 1 21 6.900v1.400H3V6.900a2.700 2.700 0 0 1 2.700-2.700H7z')+F('M3 9.900h18v8.400a2.700 2.700 0 0 1-2.700 2.700H5.700A2.700 2.700 0 0 1 3 18.300zM7 12.300v2.200h2.200v-2.200zM10.900 12.300v2.200h2.200v-2.200zM14.800 12.300v2.200H17v-2.200zM7 16.100v2.200h2.200v-2.200zM10.900 16.100v2.200h2.200v-2.200z',.85)),
'calc':('#16A34A',st('M4 7.500h6M7 4.500v6M14 7.500h6M4.800 14.800l4.400 4.400M9.200 14.800l-4.400 4.400M14 15.500h6M14 18.700h6',2.300)),
'files':('#F59E0B',F('M3 7.200a2.500 2.500 0 0 1 2.500-2.500h3.700c.7 0 1.300.3 1.800.8l1.200 1.300h6.300A2.500 2.500 0 0 1 21 9.300H3z',.7)+F('M2.900 10.500h18.200l-.7 7a2.500 2.500 0 0 1-2.500 2.200H6.100a2.500 2.500 0 0 1-2.500-2.200z')),
'note':('#F97316',F('M6.700 2.800h7.100l5.200 5.200v10.500a2.700 2.700 0 0 1-2.700 2.700H6.700A1.700 1.700 0 0 1 5 19.500v-15a1.700 1.700 0 0 1 1.700-1.700zM8.200 11v1.700h7.600V11zM8.200 14.700v1.700h5.200v-1.700z')),
'person':('#0EA5E9',F('M12 3.300a4.400 4.400 0 1 0 0 8.800 4.400 4.400 0 0 0 0-8.800zM12 13.600c-4.700 0-8.200 2.500-8.200 5.500 0 1 .8 1.800 1.800 1.800h12.800c1 0 1.800-.8 1.800-1.800 0-3-3.500-5.500-8.200-5.500z')),
'web':('#4F6BFF','<circle cx="12" cy="12" r="9.200" fill="currentColor" fill-opacity=".3"/>'+st('M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3.200 12h17.600M12 3c3.600 3.600 3.600 14.400 0 18M12 3c-3.600 3.600-3.600 14.400 0 18',1.700)),
'bag':('#EC4899',F('M8 8V7a4 4 0 0 1 8 0v1h2.200c.8 0 1.500.6 1.500 1.400l.8 8.700a2.700 2.700 0 0 1-2.700 2.900H6.200a2.700 2.700 0 0 1-2.700-2.900l.8-8.700C4.300 8.600 5 8 5.800 8zM9.900 8h4.200V7a2.100 2.100 0 0 0-4.200 0z')),
}
def svg(n,deg):
    c,g=G[n]; a={1:.90,2:.55,3:.13}[deg]; mix=lambda p,w:f'color-mix(in srgb,{c} {p}%,{w})'
    ink='#fff' if deg<3 else ('#C3CEDD' if n=='gear' else mix(82,'#fff'))
    white=(.0,.08,.26)[deg-1]
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="{S}" height="{S}" viewBox="0 0 {S} {S}"><defs>
<clipPath id="k"><path d="{D}"/></clipPath>
<linearGradient id="b" x1=".2" y1="0" x2=".8" y2="1"><stop offset="0" style="stop-color:{mix(72,'#fff')}"/><stop offset=".55" style="stop-color:{c}"/><stop offset="1" style="stop-color:{mix(84,'#000')}"/></linearGradient>
<linearGradient id="w" x1=".15" y1="0" x2=".85" y2="1"><stop offset="0" stop-color="#fff" stop-opacity="1"/><stop offset=".6" stop-color="#fff" stop-opacity=".45"/><stop offset="1" stop-color="#fff" stop-opacity=".8"/></linearGradient>
<linearGradient id="r" x1=".1" y1="0" x2=".9" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".95"/><stop offset=".32" stop-color="#fff" stop-opacity=".28"/><stop offset=".68" stop-color="#fff" stop-opacity=".14"/><stop offset="1" stop-color="#fff" stop-opacity=".75"/></linearGradient>
<linearGradient id="t" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".26"/><stop offset=".4" stop-color="#fff" stop-opacity=".08"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>
<filter id="s" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="7"/></filter>
<filter id="d" x="-30%" y="-30%" width="160%" height="170%"><feDropShadow dx="0" dy=".5" stdDeviation=".75" flood-color="{'#000' }" flood-opacity="{.24 if deg<3 else .30}"/></filter>
<linearGradient id="gl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#fff" stop-opacity=".82"/></linearGradient><mask id="m"><rect width="{S}" height="{S}" fill="url(#gl)"/></mask></defs>
<g clip-path="url(#k)"><path d="{D}" fill="url(#b)" fill-opacity="{a}"/><path d="{D}" fill="url(#w)" fill-opacity="{white}"/>
<rect width="{S}" height="190" fill="url(#t)"/>
<path d="{D}" fill="none" stroke="#fff" stroke-opacity=".30" stroke-width="16" filter="url(#s)"/>
<path d="{D}" fill="none" stroke="url(#r)" stroke-width="7"/></g>
<g mask="url(#m)"><g filter="url(#d)" color="{ink}" style="color:{ink}" transform="translate(56 56) scale(7.333)">{g}</g></g></svg>'''
if __name__=='__main__':
    with sync_playwright() as p:
        b=p.chromium.launch(); g=b.new_page(viewport={'width':S,'height':S})
        for d in(1,2,3):
            os.makedirs(f'png/{d}',exist_ok=True)
            for n in G:
                g.set_content(f'<style>*{{margin:0}}body{{background:transparent}}svg{{display:block}}</style>{svg(n,d)}'); g.screenshot(path=f'png/{d}/{n}.png',omit_background=True)
        names={1:'درجة 1 · زجاج ملوّن',2:'درجة 2 · نص شفاف',3:'درجة 3 · زجاج صافي'}
        h='<meta charset=utf-8><style>@font-face{font-family:E;src:url(/tmp/d/el-messiri-700.ttf)}*{margin:0;box-sizing:border-box}body{display:flex;width:1500px;direction:rtl}section{width:500px;height:900px;padding:38px 34px;background-size:cover;background-position:center;color:#fff}h2{font:30px E;text-align:center;margin-bottom:30px;text-shadow:0 2px 8px #0008}div{display:grid;grid-template-columns:repeat(3,1fr);gap:26px;place-items:center}img{width:112px}</style><body>'
        def row(ws): return h+''.join(f'<section style="background-image:url(file:///tmp/d/{ws})"><h2>{names[d]}</h2><div>'+''.join(f'<img src="file:///tmp/ip/png/{d}/{n}.png">' for n in list(G)[:12])+'</div></section>' for d in(1,2,3))
        q=b.new_page(viewport={'width':1500,'height':900},device_scale_factor=1.6)
        for i,ws in enumerate(('w0.jpg','w1.jpg')):
            open('p.html','w').write(row(ws)); q.goto('file:///tmp/ip/p.html'); q.wait_for_timeout(500); q.screenshot(path=f'glass-levels-{i+1}.png')

import json,urllib.request,urllib.parse,time
def q(**p):
    p.update(action='query',format='json',formatversion=2)
    r=urllib.request.Request('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode(p),headers={'User-Agent':'OmegaLiveFeed/1.0 (https://github.com/raedmohamedrow-row/omega-live)'})
    return json.load(urllib.request.urlopen(r,timeout=30))
for pre in ('Featured pictures of','Quality images of','Featured pictures by','Featured landscapes','Quality images of landscapes'):
    c={}
    while True:
        d=q(list='allcategories',acprefix=pre,aclimit=500,acprop='size',acmin=25,**c)
        for x in d['query']['allcategories']: print(x['files'],x['subcats'],x['category'])
        c=d.get('continue') or {}
        c.pop('continue',None)
        if not c or pre.endswith('by'): break
        time.sleep(1)

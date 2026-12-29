import sys
w,d=sys.argv[1:]
M={'phone':['com.samsung.android.dialer/com.samsung.android.dialer.DialtactsActivity'],
'chat':['com.samsung.android.messaging/com.android.mms.ui.ConversationComposer','com.samsung.android.messaging/com.samsung.android.messaging.ui.ConversationListActivity','com.google.android.apps.messaging/com.google.android.apps.messaging.ui.ConversationListActivity','com.google.android.apps.messaging/com.google.android.apps.messaging.main.MainActivity'],
'cam':['com.sec.android.app.camera/com.sec.android.app.camera.Camera'],
'photo':['com.sec.android.gallery3d/com.samsung.android.gallery.app.activity.GalleryActivity','com.sec.android.gallery3d/com.sec.android.gallery3d.app.GalleryOpaqueActivity'],
'gear':['com.android.settings/com.android.settings.Settings','com.android.settings/com.android.settings.SettingsActivity'],
'clock':['com.sec.android.app.clockpackage/com.sec.android.app.clockpackage.ClockPackage','com.sec.android.app.clockpackage/com.sec.android.app.clockpackage.common.activity.ClockPackage'],
'cal':['com.samsung.android.calendar/com.samsung.android.app.calendar.activity.MainActivity','com.samsung.android.calendar/com.android.calendar.AllInOneActivity'],
'calc':['com.sec.android.app.popupcalculator/com.sec.android.app.popupcalculator.Calculator'],
'files':['com.sec.android.app.myfiles/com.sec.android.app.myfiles.ui.MainActivity','com.sec.android.app.myfiles/com.sec.android.app.myfiles.external.ui.MainActivity','com.sec.android.app.myfiles/com.sec.android.app.myfiles.common.MainActivity'],
'note':['com.samsung.android.app.notes/com.samsung.android.app.notes.memolist.MemoListActivity'],
'person':['com.samsung.android.app.contacts/com.samsung.android.contacts.contactslist.PeopleActivity'],
'web':['com.sec.android.app.sbrowser/com.sec.android.app.sbrowser.SBrowserMainActivity'],
'bag':['com.sec.android.app.samsungapps/com.sec.android.app.samsungapps.SamsungAppsMainActivity','com.sec.android.app.samsungapps/com.sec.android.app.samsungapps.Main']}
H='<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
f=H+''.join(f'  <item component="ComponentInfo{{{c}}}" drawable="{n}"/>\n' for n,C in M.items() for c in C)+'</resources>\n'
g=H+'  <version>1</version>\n  <category title="OMEGA"/>\n'+''.join(f'  <item drawable="{n}"/>\n' for n in M)+'</resources>\n'
for k in('res/xml','assets'): open(f'{w}/{k}/appfilter.xml','w').write(f); open(f'{w}/{k}/drawable.xml','w').write(g)
open(f'{w}/res/values/v.xml','w').write(H+f'  <string name="app_name">OMEGA Glass {d}</string>\n  <string-array name="icon_pack">'+''.join(f'<item>{n}</item>' for n in M)+'</string-array>\n</resources>')
act=['org.adw.launcher.THEMES','org.adw.launcher.icons.ACTION_PICK_ICON','com.gau.go.launcherex.theme','com.dlto.atom.launcher.THEME','com.novalauncher.THEME','com.teslacoilsw.launcher.THEME','com.fede.launcher.THEME_ICONPACK']
cat=['com.fede.launcher.THEME_ICONPACK','com.anddoes.launcher.THEME','com.teslacoilsw.launcher.THEME','com.novalauncher.THEME']
flt=''.join(f'<intent-filter><action android:name="{a}"/><category android:name="android.intent.category.DEFAULT"/></intent-filter>' for a in act)+''.join(f'<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="{c}"/></intent-filter>' for c in cat)
open(f'{w}/AndroidManifest.xml','w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.omega.glass.level{d}">
<application android:label="@string/app_name" android:icon="@drawable/omega" android:hasCode="false" android:allowBackup="false">
<activity android:name="android.app.Activity" android:label="@string/app_name" android:exported="true">{flt}</activity></application></manifest>''')

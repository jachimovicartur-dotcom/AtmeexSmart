package com.jachimovic.tv;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.os.Build;
public class RemoteAccess extends AccessibilityService {
 static volatile RemoteAccess current;
 @Override protected void onServiceConnected(){current=this;}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){}
 @Override public void onDestroy(){if(current==this)current=null;super.onDestroy();}
 boolean press(String cmd){int action;
 switch(cmd){
 case "HOME":action=GLOBAL_ACTION_HOME;break;
 case "BACK":action=GLOBAL_ACTION_BACK;break;
 case "UP":action=GLOBAL_ACTION_DPAD_UP;break;
 case "DOWN":action=GLOBAL_ACTION_DPAD_DOWN;break;
 case "LEFT":action=GLOBAL_ACTION_DPAD_LEFT;break;
 case "RIGHT":action=GLOBAL_ACTION_DPAD_RIGHT;break;
 case "OK":action=GLOBAL_ACTION_DPAD_CENTER;break;
 default:return false;
 }
 if(Build.VERSION.SDK_INT<33 && !cmd.equals("HOME")&&!cmd.equals("BACK"))return false;
 return performGlobalAction(action);
 }
}

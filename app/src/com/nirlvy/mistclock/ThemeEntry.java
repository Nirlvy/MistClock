package com.nirlvy.mistclock;

import android.content.Context;
import android.content.ActivityNotFoundException;
import android.content.Intent;

/** Open the local theme library. Never apply a theme or ask to change wallpaper. */
enum ThemeEntry {
  LIBRARY, STORE, UNAVAILABLE;
  private static final String THEMES="com.android.thememanager";

  private static Intent localLibrary(){
    return new Intent().setClassName(THEMES,THEMES+".mine.remote.view.activity.MineResourceTabActivity")
        .putExtra("REQUEST_RESOURCE_CODE","theme");
  }

  private static boolean launch(Context activity, Intent intent) {
    if(intent==null)return false;
    try {
      activity.startActivity(intent);
      return true;
    } catch(ActivityNotFoundException|SecurityException unavailable) {
      return false;
    }
  }

  static ThemeEntry open(Context activity) {
    if(launch(activity,localLibrary()))return LIBRARY;
    for(String pkg:new String[]{"com.miui.themestore",THEMES}){
      if(launch(activity,activity.getPackageManager().getLaunchIntentForPackage(pkg)))return STORE;
    }
    return UNAVAILABLE;
  }

  static boolean openClocks(Context activity) {
    return launch(activity,new Intent().setClassName(THEMES,THEMES+".activity.ThemeTabActivity")
        .putExtra("REQUEST_RESOURCE_CODE","clock_2x4"));
  }
}

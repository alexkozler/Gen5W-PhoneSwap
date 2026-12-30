package com.hkmc.userprofile;

import android.content.Context;

import com.gen5w.phoneswap.FakeCar;

public class UserProfileManager {
    public UserProfileManager(Context context) {}
    public int getUserType() { return FakeCar.number("profile"); }
}

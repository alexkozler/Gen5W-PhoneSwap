package android.phoneprojection;

import com.gen5w.phoneswap.FakeCar;

public class WLDeviceInfo {
    private final int phone;

    WLDeviceInfo(int phone) { this.phone = phone; }

    public String getWLDevName() { return FakeCar.name(phone); }
    public int getWLDType() { return FakeCar.type(phone); }
    public boolean getWLDOnOff() { return true; }
}

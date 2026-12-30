package android.phoneprojection;

import android.util.Log;

import com.gen5w.phoneswap.FakeCar;

public class PPManager {
    public String getAAConnectedBTAddress() { return FakeCar.address(FakeCar.number("aa")); }
    public String getCPConnectedBTAddress() { return FakeCar.address(FakeCar.number("cp")); }

    public WLDeviceInfo getWLDeviceInfo(String address, String serial, int profile) {
        int phone = FakeCar.phone(address);
        return FakeCar.type(phone) == 0 ? null : new WLDeviceInfo(phone);
    }

    public boolean isWLDeviceReadyState(String address, String serial) {
        return FakeCar.get("ready_phones").contains("" + FakeCar.phone(address));
    }

    public void sendLastConnectionType(String address, String serial, boolean projection) {
        Log.i("FakeCar", "REQUEST last " + FakeCar.name(FakeCar.phone(address)));
    }

    public void sendConnectPPFromBT(String address, String serial) { FakeCar.connect(address); }
}

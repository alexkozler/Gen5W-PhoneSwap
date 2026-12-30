package android.phoneprojection;

/** Signatures only: the car framework's phone projection (system service "phoneprojection"). */
public class PPManager {
    public String getAAConnectedBTAddress() { throw new UnsupportedOperationException(); }
    public String getCPConnectedBTAddress() { throw new UnsupportedOperationException(); }
    public WLDeviceInfo getWLDeviceInfo(String address, String serial, int profile) { throw new UnsupportedOperationException(); }
    public boolean isWLDeviceReadyState(String address, String serial) { throw new UnsupportedOperationException(); }
    public void sendLastConnectionType(String address, String serial, boolean projection) { throw new UnsupportedOperationException(); }
    public void sendConnectPPFromBT(String address, String serial) { throw new UnsupportedOperationException(); }
}

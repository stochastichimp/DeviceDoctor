package app.devicedoctor.local;

class Catalog {
  static final String[] groups = {
    "Device & battery",
    "Charging",
    "Cable & USB",
    "Display & touch",
    "Audio",
    "Storage",
    "Network",
    "Bluetooth",
    "Camera",
    "Sensors",
    "Controls",
    "Location",
    "Performance",
    "Biometrics & NFC"
  };
  static final String[] catalog = {
    "SYS-01 Device overview|BAT-01 Charge level & state|BAT-02 Battery telemetry|BAT-03 Current &"
        + " charge counter|BAT-04 Power saving & thermal",
    "CHG-01 Connect power|CHG-02 Connection stability|CHG-03 Net battery power",
    "CAB-01 Compare two cables|CAB-02 Compare two chargers|USB-01 USB host discovery|USB-02"
        + " External folder integrity|USB-03 Computer transfer",
    "DSP-01 Solid colors|DSP-02 Gray uniformity|DSP-03 Touch coverage|DSP-04 Two fingers|DSP-05"
        + " Display timing|DSP-06 Brightness",
    "AUD-01 Loudspeaker|AUD-02 Earpiece|AUD-03 Stereo|AUD-04 Voice & playback|AUD-05 Room vs"
        + " speech|AUD-06 Headphones",
    "STO-01 Available space|STO-02 Write & sync|STO-03 Read & verify|STO-04 Cleanup",
    "NET-01 Active connection|NET-02 Wi-Fi link|NET-03 HTTPS access|NET-04 Request timing|NET-05"
        + " Download|NET-06 Switch networks",
    "BT-01 Bluetooth state|BT-02 Nearby BLE accessory|BT-03 Bluetooth audio",
    "CAM-01 Front & rear capture|CAM-02 Other cameras|CAM-03 Tap to focus|CAM-04 Flashlight",
    "SEN-01 Accelerometer|SEN-02 Gyroscope|SEN-03 Compass sensor|SEN-04 Proximity|SEN-05 Ambient"
        + " light",
    "CTL-01 Physical buttons|CTL-02 Vibration",
    "LOC-01 Location accuracy",
    "PER-01 CPU throughput|PER-02 Memory|PER-03 Thermal under load",
    "BIO-01 System authentication|NFC-01 Read a test tag"
  };
  static final String footer =
      "Functional checks only. Results depend on device capabilities, environment and user"
          + " participation. Not a manufacturer certification or guarantee of component health.";
  static final String quick = "SYS-01 BAT-01 BAT-04 STO-01 NET-01 DSP-03 AUD-01 CAM-01 SEN-01";
  static final String full =
      "SYS-01 BAT-01 BAT-02 BAT-03 BAT-04 STO-01 PER-02 NET-01 NET-02 DSP-01 DSP-02 DSP-03 DSP-04"
          + " DSP-05 DSP-06 AUD-04 AUD-05 AUD-01 AUD-02 AUD-03 CAM-01 CAM-02 CAM-03 CAM-04 SEN-01"
          + " SEN-02 SEN-03 SEN-04 SEN-05 CTL-01 CTL-02 BIO-01 STO-02 STO-03 STO-04 PER-01 PER-03"
          + " LOC-01 BT-01 BT-02 BT-03 AUD-06 NFC-01 CHG-01 CHG-02 CHG-03 USB-01 USB-02 USB-03";

  static String key(String x) {
    return x.substring(0, x.indexOf(' '));
  }

  static String name(String x) {
    return x.substring(x.indexOf(' ') + 1);
  }
}

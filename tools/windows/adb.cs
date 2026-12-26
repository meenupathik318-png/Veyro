// A pretend adb for testing the installer: writes down what it was asked, and says yes like a phone would.
using System; using System.IO;
class Adb { static int Main(string[] a) {
  string all = string.Join(" ", a);
  File.AppendAllText(Environment.GetEnvironmentVariable("ADB_LOG"), all + "\r\n");
  if (all.EndsWith("get-state")) Console.WriteLine("device");
  else if (all.Contains(" install ")) { string f = a[a.Length - 1]; if (!File.Exists(f) || new FileInfo(f).Length < 300000) { Console.WriteLine("Failure: no file"); return 1; } Console.WriteLine("Performing Streamed Install\r\nSuccess"); }
  else if (all.Contains("shell sh ")) Console.WriteLine("  [x] Microphone\r\n  Everything is on.");
  return Environment.GetEnvironmentVariable("ADB_FAIL") != null && all.Contains(Environment.GetEnvironmentVariable("ADB_FAIL")) ? 1 : 0;
} }

#!/usr/bin/env python3
"""Verify the generated native HOME confirmation (including real resolver output)."""
from pathlib import Path
import subprocess
import sys
import tempfile

code = Path(sys.argv[1]).read_text()
parts = []
for name in ("cajuzHomeComponent", "cajuzHomeResult", "cajuzHasHomeCandidate",
             "cajuzResolvedHome", "cajuzConfirmResolvedHome"):
    i = next(code.index("    private static " + t + " " + name + "(") for t in ("String", "boolean", "void") if "    private static " + t + " " + name + "(" in code)
    a = code.rfind("\n", 0, i)
    b = code.index("\n    }", i) + len("\n    }")
    parts.append(code[a:b])
for mode, expected, marker in [
    ("applyFree", "HOME_ACTIVITY", 'latest.put("mode",FREE)'),
    ("applyOriginal", "prior", 's.put("mode",ORIGINAL)'),
]:
    start = code.index("    private static void " + mode + "(Context c)")
    section = code[start:code.index("\n    }", start)]
    assert section.index("cmd package set-home-activity") < section.index(
        "cajuzConfirmResolvedHome(adb," + expected) < section.index(marker) < section.index(
        "homeAfter(adb)")
    assert section.count("cmd package set-home-activity") == 1
    assert '"homeReverted"' not in section[:section.index("cajuzConfirmResolvedHome(adb," + expected)]
    assert "homeHolder(adb)" not in section

harness = r'''
import java.io.IOException;
public final class HomeConfirmationProof {
    static final String CAJUZ="br.com.cajuz.tv/br.com.cajuz.tv.HomeActivity";
    static final String GOOGLE="com.google.android.tvlauncher/.MainActivity";
    static final String META="priority=2 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true\n";
    static class Adb {
        int calls;
        final String[] responses;
        Adb(String... r) { responses=r; }
        String shell(String command) {
            if (!command.startsWith("cmd package resolve-activity --brief --user 0 ")) throw new AssertionError(command);
            return responses[Math.min(calls++,responses.length-1)];
        }
    }
    static class SystemClock { static void sleep(long ms) {} }
    static void expect(boolean ok) { if(!ok)throw new AssertionError(); }
    static void denied(String expected, String output) throws Exception {
        Adb a=new Adb(output);
        try{cajuzConfirmResolvedHome(a,expected,"unconfirmed");throw new AssertionError("Unexpected success");}
        catch(IOException e){expect(e.getMessage().equals("unconfirmed"));expect(a.calls==6);}
    }
    public static void main(String[] args) throws Exception {
        denied(CAJUZ,META+GOOGLE+"\n");
        denied(CAJUZ,"Success\n");
        denied(CAJUZ,"android/com.android.internal.app.ResolverActivity\n");
        denied(CAJUZ,"br.com.cajuz.tv/.AnotherActivity\n");
        denied(CAJUZ,"br.com.cajuz.tv.extra/.HomeActivity\n");
        denied(CAJUZ,"br.com.cajuz.tv/.HomeActivity\n"+GOOGLE+"\n");
        denied(GOOGLE,"br.com.cajuz.tv/.HomeActivity\n");
        Adb eventual=new Adb(META+GOOGLE+"\n","priority=0\r\nbr.com.cajuz.tv/.HomeActivity\r\n");
        cajuzConfirmResolvedHome(eventual,CAJUZ,"unconfirmed");
        expect(eventual.calls==2);
        cajuzConfirmResolvedHome(new Adb("com.google.android.tvlauncher/com.google.android.tvlauncher.MainActivity\n"),GOOGLE,"unconfirmed");
        expect(cajuzHasHomeCandidate(META + GOOGLE + "\n", "com.google.android.tvlauncher/com.google.android.tvlauncher.MainActivity"));
        expect(!cajuzHasHomeCandidate("com.google.android.tvlauncher.extra/.MainActivity\n", GOOGLE));
        System.out.println("PASS: reject role-only/ambiguous results; confirm exact components and native restoration.");
    }
'''
with tempfile.TemporaryDirectory() as temp:
    work = Path(temp)
    (work / "HomeConfirmationProof.java").write_text(harness + "\n".join(parts) + "\n}\n")
    subprocess.run(["javac", "HomeConfirmationProof.java"], cwd=work, check=True)
    subprocess.run(["java", "-cp", str(work), "HomeConfirmationProof"], cwd=work, check=True)

"""Exercise the public updater on a fresh hosted AOSP emulator. Caller verifies both signed APKs."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import time
from xml.etree import ElementTree

from public_apks import BASE_CODE
from release import PACKAGE, REPOSITORY

SERIAL = "emulator-5556"
ACTIVITY = PACKAGE + "/io.github.thiagojosetj.gym.ui.MainActivity"
INSTALLER = "com.android.packageinstaller"
PROBE = PACKAGE + "testprobe"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def hosted():
    require(sys.platform == "linux" and os.getenv("CI") == "true"
            and os.getenv("GITHUB_ACTIONS") == "true" and os.getenv("RUNNER_OS") == "Linux"
            and os.getenv("RUNNER_ENVIRONMENT") == "github-hosted"
            and os.getenv("ANDROID_SERIAL") == SERIAL
            and os.getenv("GITHUB_REPOSITORY") == REPOSITORY
            and not any(os.getenv(k) for k in ("ADB_SERVER_SOCKET", "ANDROID_ADB_SERVER_ADDRESS",
                                               "ANDROID_ADB_SERVER_PORT")),
            "Only the dedicated hosted Linux emulator is allowed.")


def _command(*args):
    hosted()
    executable = Path(os.environ["ANDROID_HOME"]) / "platform-tools/adb"
    return subprocess.run([executable, "-s", SERIAL, *args], capture_output=True, timeout=45)


def adb(*args):
    result = _command(*args)
    require(result.returncode == 0, "Emulator command failed.")
    return result.stdout.decode("utf-8", errors="replace").strip()


def shell(*args):
    return adb("shell", *args)


def ready():
    hosted()
    require(adb("get-state") == "device" and shell("getprop", "ro.kernel.qemu") == "1"
            and shell("getprop", "sys.boot_completed") == "1"
            and shell("am", "get-current-user") == "0", "Expected a booted emulator, user 0.")
    packages = shell("pm", "list", "packages", "-u").splitlines()
    require(len(packages) > 20 and all(p.startswith("package:") for p in packages)
            and "package:" + PACKAGE not in packages and "package:" + PROBE not in packages,
            "Expected a fresh emulator.")


def install_probe():
    ready()
    path = Path(os.environ["RUNNER_TEMP"]) / "flowgym-workout-probe.apk"
    require(path.is_file() and "Success" in adb("install", "-t", "--user", "0", str(path)).splitlines(),
            "Cannot install the test-only workout probe.")


def workout_screen():
    # uiautomator dump requires a full idle second. The active session updates every second.
    output = shell("am", "instrument", "-w", "-r", PROBE + "/.WorkoutProbe").splitlines()
    key = "INSTRUMENTATION_RESULT: workout="
    frames = [line[len(key):] for line in output if line.startswith(key)]
    require(len(frames) == 1 and output[-1] == "INSTRUMENTATION_CODE: -1", "Workout probe failed.")
    root = ElementTree.fromstring(frames[0])
    require(root.tag == "hierarchy", "Unexpected workout frame.")
    return controls(root)


def screen():
    # dump to emulated storage. /dev/tty may not exist on a headless adb transport.
    path = "/sdcard/flowgym-upgrade.xml"
    if "dumped to" not in shell("uiautomator", "dump", path):
        return []
    xml = adb("exec-out", "cat", path)
    end = xml.find("</hierarchy>")
    if end < 0:
        return []
    root = ElementTree.fromstring(xml[:end + len("</hierarchy>")])
    return controls(root)


def controls(root):
    """Keep each label with its own clickable row and bind input only to the first set."""
    nodes = []

    def visit(element, clickable=None, first=False, menu=None):
        attrs = element.attrib
        if attrs.get("package") != PACKAGE or attrs.get("enabled") != "true":
            clickable = menu = None
        else:
            if attrs.get("clickable") == "true":
                clickable = attrs
            if attrs.get("class") == "android.widget.ListView":
                menu = attrs
        if not first:
            first = any(child.get("package") == PACKAGE
                        and child.get("resource-id", "").endswith(":id/button_done")
                        and child.get("content-desc") == "Série 1: marcar como feita"
                        for child in element)
        if element.tag == "node":
            nodes.append(dict(attrs, action=clickable, first_set=first, menu=menu))
        for child in element:
            visit(child, clickable, first, menu)

    visit(root)
    return nodes


def find(nodes, control, package=PACKAGE):
    matches = [n for n in nodes if n.get("package") == package
               and n.get("resource-id", "").endswith(":id/" + control)
               and n.get("enabled") == "true"]
    require(len(matches) <= 1, "Ambiguous UI control.")
    return matches[0] if matches else None


def rectangle(node):
    bounds = re.fullmatch(r"\[(\d+),(\d+)]\[(\d+),(\d+)]", node["bounds"])
    require(bounds, "Missing control bounds.")
    left, top, right, bottom = map(int, bounds.groups())
    require(left < right and top < bottom, "Empty control bounds.")
    return left, top, right, bottom


def tap(node, *, label=None):
    require(node.get("clickable") == "true", "Expected a clickable control.")
    left, top, right, bottom = rectangle(node)
    if label is not None:
        # Menus sometimes expose the whole list as clickable. Aim at the matched label.
        x1, y1, x2, y2 = rectangle(label)
        require(left <= x1 < x2 <= right and top <= y1 < y2 <= bottom, "Label outside row.")
        left, top, right, bottom = x1, y1, x2, y2
    tap_center((left, top, right, bottom))


def tap_center(bounds):
    left, top, right, bottom = bounds
    shell("input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def report(nodes):
    # Log identifiers and a small, fixed set of status categories only. Never echo UI content.
    labels = set()
    for node in nodes:
        key = node.get("resource-id", "")
        if re.fullmatch(r"[a-zA-Z0-9._]+:id/[a-zA-Z0-9_]+", key):
            labels.add(key)
        if node.get("package") == PACKAGE and key.endswith(":id/update_status"):
            for prefix, category in [
                    ("Não foi possível consultar", "check_failed"), ("Você já tem", "current"),
                    ("A atualização não foi concluída", "install_failed"),
                    ("O Android precisa", "confirmation_required"), ("Baixando", "downloading"),
                    ("Aguardando", "installing")]:
                if node.get("text", "").startswith(prefix):
                    labels.add(category)
    print("Visible IDs and status flags:", " ".join(sorted(labels)[:50]), flush=True)


def wait_for(control, checked=None, scroll=False, timeout=35, *, text=None, first_set=False, workout=False):
    nodes = []
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        nodes = workout_screen() if first_set or workout else screen()
        candidates = [n for n in nodes if (text is None or n.get("text", "").casefold() == text.casefold())
                      and (not first_set or n.get("first_set"))]
        node = find(candidates, control)
        if node and (checked is None or node.get("checked") == checked):
            return node
        if not node and scroll and any(n.get("package") == PACKAGE and n.get("scrollable") == "true"
                                       for n in nodes):
            shell("input", "swipe", "480", "1240", "480", "770", "520")
        time.sleep(0.5)
    report(nodes)
    raise SystemExit("Missing or unexpected FlowGym control: " + control)


def launch():
    shell("am", "start", "-W", "-S", "-n", ACTIVITY)


def settings():
    launch()
    tap(wait_for("action_settings"))


def version():
    match = re.search(r"^\s*versionCode=(\d+)\b", shell("dumpsys", "package", PACKAGE), re.M)
    return int(match[1]) if match else None


def check_installed(apk, code):
    path = shell("pm", "path", PACKAGE).removeprefix("package:")
    random_id = r"[A-Za-z0-9_+=-]+"
    location = rf"/data/app/(?:~~{random_id}/)?{re.escape(PACKAGE)}-{random_id}/base\.apk"
    require(version() == code and re.fullmatch(location, path),
            "Unexpected installed package or version.")
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    require(shell("sha256sum", path).startswith(digest + " "), "Installed APK differs from release.")


def await_install(code):
    confirmed = False
    nodes = []
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline:
        if version() == code:
            require(confirmed, "Manual update missed the confirmation dialog.")
            return
        nodes = screen()
        button = find(nodes, "button1", INSTALLER)
        if button and not confirmed:
            require(button.get("text", "").casefold() in {"update", "atualizar"}
                    and any(n.get("package") == INSTALLER and n.get("text") == "FlowGym" for n in nodes),
                    "Unexpected installer prompt.")
            print("Confirming the Android installer prompt for FlowGym.", flush=True)
            tap(button)
            confirmed = True
        time.sleep(1)
    report(nodes)
    raise SystemExit("Public update did not finish.")


def tap_row(control, label):
    item = wait_for(control, text=label)
    target = item.get("action")
    require(target and target.get("package") == PACKAGE, "Missing clickable FlowGym row.")
    tap(target, label=item)


def start_from_menu():
    # PopupMenu dispatches list item clicks. Its labels need not have a clickable ancestor.
    wait_for("title", text="Iniciar treino")
    titles = [n for n in screen() if n.get("resource-id", "").endswith(":id/title")]
    expected = ["Iniciar treino", "Editar", "Duplicar", "Arquivar", "Excluir"]
    require([n.get("text") for n in titles] == expected, "Unexpected template menu.")
    menu = titles[0].get("menu")
    require(menu and all(n.get("menu") is menu for n in titles), "Expected one enabled template menu.")
    left, top, right, bottom = rectangle(menu)
    common_left, common_right = left, right
    bounds = [rectangle(title) for title in titles]
    for x1, y1, x2, y2 in bounds:
        common_left, common_right = max(common_left, x1), min(common_right, x2)
        require(left <= x1 < x2 <= right and top <= y1 < y2 <= bottom and common_left < common_right,
                "Misaligned template menu items.")
        top = y2
    tap_center(bounds[0])


def enter_fixture(control, *, first_set=False):
    # Fixed literals only. Never interpolate text read from a screen into shell arguments.
    value = {"name_input": "FlowGymCI", "search_input": "supino reto",
             "weight_input": "40", "reps_input": "10"}[control]
    field = wait_for(control, first_set=first_set)
    require(field.get("class") == "android.widget.EditText", "Expected an editable field.")
    tap(field)
    shell("input", "text", value.replace(" ", "%s"))
    wait_for(control, text=value, first_set=first_set)
    if "mInputShown=true" in shell("dumpsys", "input_method"):
        shell("input", "keyevent", "KEYCODE_BACK")


def record_workout():
    print("Recording a synthetic workout in the previous public release.", flush=True)
    launch()
    # Avoid a system dialog covering the exercise fields on the disposable API 35 emulator.
    shell("pm", "grant", "--user", "0", PACKAGE, "android.permission.POST_NOTIFICATIONS")
    tap(wait_for("templateListFragment"))
    tap(wait_for("fab_new"))
    enter_fixture("name_input")
    tap(wait_for("button_add"))
    enter_fixture("search_input")
    tap_row("name", "Supino reto com barra")
    tap(wait_for("button_add_selected", text="Adicionar 1 exercício"))
    tap(wait_for("action_save"))
    wait_for("name", text="FlowGymCI")
    print("Opening the active template menu.", flush=True)
    tap(wait_for("button_more"))
    start_from_menu()
    wait_for("progress", text="0 de 3 séries", workout=True)
    print("Entering the synthetic set.", flush=True)
    enter_fixture("weight_input", first_set=True)
    enter_fixture("reps_input", first_set=True)
    tap(wait_for("button_done", first_set=True))
    wait_for("progress", text="1 de 3 séries", workout=True)
    tap(wait_for("rest_skip", workout=True))
    tap(wait_for("button_finish", workout=True))
    wait_for("alertTitle", text="Finalizar treino?", workout=True)
    tap(wait_for("button1", text="Finalizar", workout=True))
    wait_for("alertTitle", text="Treino concluído", workout=True)
    tap(wait_for("button1", text="Fechar", workout=True))


def check_history():
    # A cold start on both sides of the upgrade excludes state left in memory.
    print("Checking recorded values in history after a cold start.", flush=True)
    launch()
    tap(wait_for("historyListFragment"))
    tap_row("name", "FlowGymCI")
    wait_for("name", text="Supino reto com barra", scroll=True)
    wait_for("performed", text="10 reps · 40 lb", scroll=True)


def scheduled():
    """API 35 reports CMD_ERR_NO_JOB (-1001) through the shell's one-byte exit status."""
    job = "18271"  # UpdatePreferences.JOB_ID
    result = _command("shell", "cmd", "jobscheduler", "get-job-state", "-u", "0", PACKAGE, job)
    status = result.stdout.decode("utf-8", errors="replace").strip()
    if result.returncode == (-1001 & 255):
        missing = f"Could not find job {job} in package {PACKAGE} / user 0"
        require(re.fullmatch(rf"unknown\(u0a[0-9]+/jid{job}\)", status)
                and result.stderr.strip() == missing.encode(), "Unexpected missing-job response.")
        return False
    require(result.returncode == 0 and status
            and set(status.split()) <= {"waiting", "pending", "active", "ready"},
            "Cannot verify the update job on the emulator.")
    return True


def automatic_switch(enabled):
    switch = wait_for("update_automatic", "true" if enabled else "false", scroll=True)
    require(scheduled() == enabled, "The Android job and automatic update preference disagree.")
    return switch


def choose_automatic(button, label):
    action = wait_for(button)
    require(action.get("text", "").casefold() == label.casefold()
            and any(n.get("package") == PACKAGE and n.get("text") == "Ativar atualizações automáticas?"
                    for n in screen()), "Unexpected automatic update prompt.")
    require(not scheduled(), "A job started before confirmation.")
    tap(action)


def verify_automatic_consent():
    tap(wait_for("open_updates", scroll=True))
    tap(automatic_switch(False))
    choose_automatic("button2", "Cancelar")
    tap(automatic_switch(False))
    choose_automatic("button1", "Ativar")
    tap(automatic_switch(True))
    automatic_switch(False)
    print("Verified opt-in, cancellation and removal of the Android update job.", flush=True)


def upgrade(old, new, old_code, new_code):
    require(old_code == BASE_CODE and new_code > old_code and old.is_file() and new.is_file()
            and not old.samefile(new), "Expected two verified releases starting at 0.10.8.")
    install_probe()
    print("Starting clean public upgrade on the hosted emulator.", flush=True)
    require("Success" in adb("install", "--user", "0", str(old.resolve())).splitlines(),
            "Initial installation failed.")
    check_installed(old, old_code)
    print("Verified the initial APK. Selecting a local preference.", flush=True)
    settings()
    wait_for("theme_system", "true")
    tap(wait_for("theme_dark"))
    wait_for("theme_dark", "true")
    wait_for("unit_kg", "true", scroll=True)
    tap(wait_for("unit_lb", scroll=True))
    wait_for("unit_lb", "true")
    record_workout()
    check_history()
    settings()
    tap(wait_for("open_updates", scroll=True))
    print("Checking public updates from the installed app.", flush=True)
    tap(wait_for("update_check"))
    install = wait_for("update_install", timeout=60)
    require(f"({new_code})" in wait_for("update_status")["text"], "Unexpected public release.")
    print("Verified the stable version in the app. Checking permission refusal.", flush=True)
    tap(install)
    cancel = wait_for("button2")
    require(cancel.get("text", "").casefold() == "cancelar"
            and any(n.get("package") == PACKAGE and n.get("text") == "Permitir a instalação pelo FlowGym?"
                    for n in screen()), "Unexpected app prompt.")
    tap(cancel)
    wait_for("update_install")
    check_installed(old, old_code)
    # Grant only to this package on the disposable emulator. The Android confirmation still applies.
    shell("appops", "set", "--user", "0", PACKAGE, "REQUEST_INSTALL_PACKAGES", "allow")
    print("Requesting a confirmed update after the permission grant.", flush=True)
    tap(wait_for("update_install"))
    await_install(new_code)
    check_installed(new, new_code)
    settings()
    wait_for("theme_dark", "true")
    wait_for("unit_lb", "true", scroll=True)
    verify_automatic_consent()
    check_history()
    print(f"Public in-app upgrade {old_code} -> {new_code} retained history, theme and unit on {SERIAL}.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("old", type=Path)
    parser.add_argument("new", type=Path)
    parser.add_argument("old_code", type=int)
    parser.add_argument("new_code", type=int)
    args = parser.parse_args()
    try:
        upgrade(args.old, args.new, args.old_code, args.new_code)
    except (OSError, subprocess.SubprocessError, ElementTree.ParseError, KeyError, ValueError):
        raise SystemExit("Emulator or UI unavailable.") from None

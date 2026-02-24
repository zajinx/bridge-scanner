const { execSync } = require('child_process');

// Characters that have special meaning in SendKeys and must be escaped with braces
const SENDKEYS_SPECIAL = ['+', '^', '%', '~', '(', ')', '{', '}', '[', ']'];

function escapeSendKeys(text) {
  let escaped = '';
  for (const ch of text) {
    if (SENDKEYS_SPECIAL.includes(ch)) {
      escaped += `{${ch}}`;
    } else {
      escaped += ch;
    }
  }
  return escaped;
}

/**
 * Type text into the active window using PowerShell SendKeys.
 * @param {string} text - The barcode text to type
 * @param {string} suffix - "enter", "tab", or "none"
 */
function typeText(text, suffix = 'enter') {
  let keys = escapeSendKeys(text);

  if (suffix === 'enter') {
    keys += '{ENTER}';
  } else if (suffix === 'tab') {
    keys += '{TAB}';
  }

  // Build PowerShell command — use single quotes inside to avoid shell escaping issues
  // We pass the keys string as a Base64-encoded command to avoid quoting nightmares
  const psScript = `Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.SendKeys]::SendWait('${keys.replace(/'/g, "''")}')`;
  const encoded = Buffer.from(psScript, 'utf16le').toString('base64');

  execSync(`powershell -NoProfile -EncodedCommand ${encoded}`, {
    timeout: 5000,
    windowsHide: true,
  });
}

module.exports = { typeText };

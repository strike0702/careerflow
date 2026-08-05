const BR_PLACEHOLDER = '\u0000BR\u0000'
const BR_PATTERN = /<br\s*\/?>/gi

function isTableRow(line: string): boolean {
  const trimmed = line.trim()
  return trimmed.startsWith('|') && trimmed.endsWith('|')
}

/**
 * LLMs often emit HTML `<br>` inside markdown. GFM table cells cannot contain
 * literal newlines, and react-markdown escapes raw HTML in cells anyway.
 * Replace `<br>` with a space inside table rows, newlines elsewhere.
 */
export function normalizeCopilotMarkdown(content: string): string {
  const withPlaceholder = content.replace(BR_PATTERN, BR_PLACEHOLDER)
  const stripped = withPlaceholder.replace(/<[^>]+>/g, '')

  return stripped
    .split('\n')
    .map((line) => {
      const replacement = isTableRow(line) ? ' ' : '\n'
      return line.replace(new RegExp(BR_PLACEHOLDER, 'g'), replacement).replace(/  +/g, ' ')
    })
    .join('\n')
}

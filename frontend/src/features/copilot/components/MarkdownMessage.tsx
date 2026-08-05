import { memo, type ComponentPropsWithoutRef, type ReactNode } from 'react'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import rehypeHighlight from 'rehype-highlight'
import 'highlight.js/styles/github-dark.css'
import { CopyButton } from '@/features/copilot/components/CopyButton'
import { normalizeCopilotMarkdown } from '@/features/copilot/lib/normalizeCopilotMarkdown'

interface MarkdownMessageProps {
  content: string
}

function extractText(node: ReactNode): string {
  if (node == null || typeof node === 'boolean') {
    return ''
  }
  if (typeof node === 'string' || typeof node === 'number') {
    return String(node)
  }
  if (Array.isArray(node)) {
    return node.map(extractText).join('')
  }
  if (typeof node === 'object' && 'props' in node) {
    return extractText((node as { props: { children?: ReactNode } }).props.children)
  }
  return ''
}

function CodeBlock({ children }: ComponentPropsWithoutRef<'pre'>) {
  const code = extractText(children).replace(/\n$/, '')
  return (
    <div className="group relative my-3 overflow-hidden rounded-lg border border-border bg-[#0d1117]">
      <div className="absolute right-2 top-2 opacity-0 transition-opacity group-hover:opacity-100 focus-within:opacity-100">
        <CopyButton value={code} className="bg-white/10 text-zinc-200 hover:bg-white/20 hover:text-white" />
      </div>
      <pre className="overflow-x-auto p-4 text-[13px] leading-relaxed">{children}</pre>
    </div>
  )
}

function InlineCode({ className, children }: ComponentPropsWithoutRef<'code'>) {
  // rehype-highlight adds an `hljs`/`language-*` class to block code; inline
  // code has none, so we only style the "bare" case here.
  const isBlock = className?.includes('language-') || className?.includes('hljs')
  if (isBlock) {
    return <code className={className}>{children}</code>
  }
  return (
    <code className="rounded bg-muted px-1.5 py-0.5 font-mono text-[0.85em] text-foreground">{children}</code>
  )
}

/**
 * Renders assistant content as Markdown with GitHub-flavoured extensions,
 * syntax-highlighted code blocks, and per-block copy buttons. Memoised so a
 * completed message is not re-parsed on every streaming tick of a sibling.
 */
export const MarkdownMessage = memo(function MarkdownMessage({ content }: MarkdownMessageProps) {
  const normalizedContent = normalizeCopilotMarkdown(content)

  return (
    <div className="prose-copilot text-sm leading-relaxed">
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        rehypePlugins={[[rehypeHighlight, { detect: true, ignoreMissing: true }]]}
        components={{
          pre: CodeBlock,
          code: InlineCode,
          a: ({ href, children }) => (
            <a
              href={href}
              target="_blank"
              rel="noreferrer noopener"
              className="font-medium text-primary underline underline-offset-2"
            >
              {children}
            </a>
          ),
          ul: ({ children }) => <ul className="my-2 list-disc space-y-1 pl-5">{children}</ul>,
          ol: ({ children }) => <ol className="my-2 list-decimal space-y-1 pl-5">{children}</ol>,
          p: ({ children }) => <p className="my-2 whitespace-pre-line first:mt-0 last:mb-0">{children}</p>,
          h1: ({ children }) => <h1 className="mb-2 mt-3 text-lg font-semibold">{children}</h1>,
          h2: ({ children }) => <h2 className="mb-2 mt-3 text-base font-semibold">{children}</h2>,
          h3: ({ children }) => <h3 className="mb-1 mt-2 text-sm font-semibold">{children}</h3>,
          blockquote: ({ children }) => (
            <blockquote className="my-2 border-l-2 border-border pl-3 italic text-muted-foreground">
              {children}
            </blockquote>
          ),
          table: ({ children }) => (
            <div className="my-3 overflow-x-auto">
              <table className="w-full border-collapse text-left text-xs">{children}</table>
            </div>
          ),
          th: ({ children }) => (
            <th className="align-top border border-border px-2 py-1 font-semibold">{children}</th>
          ),
          td: ({ children }) => (
            <td className="align-top border border-border px-2 py-1">{children}</td>
          ),
        }}
      >
        {normalizedContent}
      </ReactMarkdown>
    </div>
  )
})

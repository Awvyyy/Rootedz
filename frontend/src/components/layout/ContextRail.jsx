import { BookOpen, GitBranch, MessageSquareText } from 'lucide-react'

export function ContextRail() {
  return (
    <aside className="context-rail" aria-label="About Rootedz">
      <section className="context-section">
        <p className="eyebrow">How it works</p>
        <h2>Discussions grow like trees</h2>
        <ol className="structure-list">
          <li>
            <BookOpen aria-hidden="true" />
            <span>
              <strong>Root</strong>
              community or topic
            </span>
          </li>
          <li>
            <GitBranch aria-hidden="true" />
            <span>
              <strong>Branch</strong>
              post within a Root
            </span>
          </li>
          <li>
            <MessageSquareText aria-hidden="true" />
            <span>
              <strong>Leaf</strong>
              comment on a post
            </span>
          </li>
        </ol>
      </section>

      <section className="context-section context-section--rules">
        <p className="eyebrow">Before posting</p>
        <p>
          Stay on the Root&apos;s topic, write a clear title, and challenge ideas - not
          people.
        </p>
      </section>
    </aside>
  )
}

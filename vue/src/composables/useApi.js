/**
 * 게시판 API composable
 */
export function useApi() {
  const BASE = '/api/posts'

  async function fetchList(type) {
    const r = await fetch(`${BASE}?type=${type}`)
    if (!r.ok) throw new Error(r.status)
    return r.json()
  }

  async function fetchPost(id) {
    const r = await fetch(`${BASE}/${id}`)
    if (!r.ok) throw new Error(r.status)
    return r.json()
  }

  async function createPost(type, body) {
    const r = await fetch(`${BASE}?type=${type}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })
    if (!r.ok) throw new Error(r.status)
    return r.json()
  }

  async function updatePost(id, body) {
    const r = await fetch(`${BASE}/${id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })
    if (!r.ok) throw new Error(r.status)
    return r.json()
  }

  async function deletePost(id) {
    const r = await fetch(`${BASE}/${id}`, { method: 'DELETE' })
    if (!r.ok) throw new Error(r.status)
  }

  return { fetchList, fetchPost, createPost, updatePost, deletePost }
}

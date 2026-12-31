package main

// A small, fast reader for Starsector's campaign.xml. The game writes one object
// tree where z="5" names an object and ref="5" points back to it.

import (
	"bytes"
	"errors"
	"strconv"
	"strings"
)

type attr struct{ k, v string }

type Node struct {
	Tag    string
	Attrs  []attr
	Kids   []*Node
	Parent *Node
	Text   string
}

func (n *Node) Get(k string) string {
	if n == nil {
		return ""
	}
	for _, a := range n.Attrs {
		if a.k == k {
			return a.v
		}
	}
	return ""
}

func (n *Node) Child(tag string) *Node {
	if n == nil {
		return nil
	}
	for _, c := range n.Kids {
		if c.Tag == tag {
			return c
		}
	}
	return nil
}

func (n *Node) Path(tags ...string) *Node {
	for _, t := range tags {
		n = n.Child(t)
	}
	return n
}

func (n *Node) ChildText(tag string) string {
	if c := n.Child(tag); c != nil {
		return strings.TrimSpace(c.Text)
	}
	return ""
}

func (n *Node) Walk(f func(*Node) bool) {
	if n == nil || !f(n) {
		return
	}
	for _, c := range n.Kids {
		c.Walk(f)
	}
}

func unescape(b []byte) string {
	if bytes.IndexByte(b, '&') < 0 {
		return string(b)
	}
	var sb strings.Builder
	for i := 0; i < len(b); i++ {
		if b[i] == '&' {
			if j := bytes.IndexByte(b[i:], ';'); j > 1 && j < 12 {
				e := string(b[i+1 : i+j])
				ok := true
				switch e {
				case "amp":
					sb.WriteByte('&')
				case "lt":
					sb.WriteByte('<')
				case "gt":
					sb.WriteByte('>')
				case "quot":
					sb.WriteByte('"')
				case "apos":
					sb.WriteByte('\'')
				default:
					ok = false
					if e[0] == '#' {
						base, s := 10, e[1:]
						if len(s) > 1 && (s[0] == 'x' || s[0] == 'X') {
							base, s = 16, s[1:]
						}
						if v, err := strconv.ParseInt(s, base, 32); err == nil {
							sb.WriteRune(rune(v))
							ok = true
						}
					}
				}
				if ok {
					i += j
					continue
				}
			}
		}
		sb.WriteByte(b[i])
	}
	return sb.String()
}

var errCut = errors.New("the save is incomplete; the game may still be writing it")

func isSpace(c byte) bool { return c == ' ' || c == '\n' || c == '\t' || c == '\r' }

func parseXML(b []byte) (*Node, error) {
	names := map[string]string{}
	in := func(x []byte) string {
		if s, ok := names[string(x)]; ok {
			return s
		}
		s := string(x)
		names[s] = s
		return s
	}
	root := &Node{}
	cur := root
	i, n := 0, len(b)
	for i < n {
		if b[i] != '<' {
			j := bytes.IndexByte(b[i:], '<')
			if j < 0 {
				break
			}
			if cur.Text == "" && len(cur.Kids) == 0 {
				if t := bytes.TrimSpace(b[i : i+j]); len(t) > 0 {
					cur.Text = unescape(t)
				}
			}
			i += j
			continue
		}
		if i+1 >= n {
			return nil, errCut
		}
		switch b[i+1] {
		case '/':
			j := bytes.IndexByte(b[i:], '>')
			if j < 0 || cur.Parent == nil {
				return nil, errCut
			}
			if string(b[i+2:i+j]) != cur.Tag {
				return nil, errors.New("the save has a tag that does not match: " + cur.Tag)
			}
			cur = cur.Parent
			i += j + 1
		case '?':
			j := bytes.Index(b[i:], []byte("?>"))
			if j < 0 {
				return nil, errCut
			}
			i += j + 2
		case '!':
			end := []byte(">")
			if bytes.HasPrefix(b[i:], []byte("<!--")) {
				end = []byte("-->")
			} else if bytes.HasPrefix(b[i:], []byte("<![CDATA[")) {
				end = []byte("]]>")
			}
			j := bytes.Index(b[i:], end)
			if j < 0 {
				return nil, errCut
			}
			if len(end) == 3 && end[0] == ']' && cur.Text == "" {
				cur.Text = string(b[i+9 : i+j])
			}
			i += j + len(end)
		default:
			i++
			s := i
			for i < n && b[i] != '>' && b[i] != '/' && !isSpace(b[i]) {
				i++
			}
			nd := &Node{Tag: in(b[s:i]), Parent: cur}
			cur.Kids = append(cur.Kids, nd)
			for {
				for i < n && isSpace(b[i]) {
					i++
				}
				if i >= n {
					return nil, errCut
				}
				if b[i] == '>' {
					i++
					cur = nd
					break
				}
				if b[i] == '/' {
					i += 2
					break
				}
				s = i
				for i < n && b[i] != '=' {
					i++
				}
				if i+1 >= n {
					return nil, errCut
				}
				k := in(b[s:i])
				q := b[i+1]
				i += 2
				j := bytes.IndexByte(b[i:], q)
				if j < 0 {
					return nil, errCut
				}
				nd.Attrs = append(nd.Attrs, attr{k, unescape(b[i : i+j])})
				i += j + 1
			}
		}
	}
	if cur != root || len(root.Kids) == 0 {
		return nil, errCut
	}
	return root.Kids[0], nil
}

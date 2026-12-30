import Nav from './components/nav'

export const metadata = {
  title: 'Escala Litúrgica',
  description: 'Gate de código da paróquia e escala dos ministros',
}

export default function RootLayout({ children }) {
  return (
    <html lang="pt-BR">
      <head>
        <meta charSet="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1" />
        <meta name="theme-color" content="#0f62fe" />
        <link rel="manifest" href="/manifest.json" />
      </head>
      <body>
        <Nav />
        {children}
      </body>
    </html>
  )
}
